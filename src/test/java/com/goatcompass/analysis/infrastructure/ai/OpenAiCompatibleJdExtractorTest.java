package com.goatcompass.analysis.infrastructure.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.goatcompass.analysis.domain.model.valueobject.JdExtraction;
import com.goatcompass.taxonomy.api.TaxonomyApi.CatalogDigest;
import com.goatcompass.taxonomy.api.TaxonomyApi.DigestEntry;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/** Không gọi LLM thật: kiểm tra cấu hình tắt/bật, request, đọc JSON trả về và xử lý lỗi bằng server HTTP giả. */
class OpenAiCompatibleJdExtractorTest {
    private static final CatalogDigest CATALOG = new CatalogDigest(
            List.of(new DigestEntry("marketing", "Marketing", "Marketing")),
            List.of(new DigestEntry("seo-specialist", "Chuyên viên SEO", "SEO Specialist")),
            List.of(new DigestEntry("seo", "SEO (tối ưu công cụ tìm kiếm)", "Search Engine Optimization")),
            List.of());
    private static final String EXTRACTION = """
            {"occupation":{"code":"seo-specialist","nameVi":"","nameEn":"","titleInJd":"Chuyên viên SEO",
             "jobFamilyCode":"","jobFamilyNameVi":"","jobFamilyNameEn":"","evidence":"Tuyển chuyên viên SEO"},
             "skills":[{"code":"seo","nameVi":"SEO","nameEn":"SEO","kind":"TECHNICAL","weeksToWorking":6,
              "level":2,"essential":false,"evidence":"biết SEO"}],
             "credentials":[]}""";

    private static OpenAiCompatibleJdExtractor extractor(String baseUrl, String model) {
        return new OpenAiCompatibleJdExtractor(baseUrl, "sk-test", model, 0.2, 10, 4096, "none");
    }

    @Test
    void disabledWithoutBaseUrlOrModel() {
        assertThat(extractor(" ", "gemini-3.5-flash-lite").isEnabled()).isFalse();
        assertThat(extractor("http://localhost:1", "").isEnabled()).isFalse();
        assertThat(extractor("", "m").extract("JD", CATALOG)).isEmpty();
    }

    @Test
    void requestCarriesSettingsCatalogAndSchema() {
        Map<String, Object> body = extractor("http://localhost:1", "gemini-3.5-flash-lite")
                .requestBody("Tuyển chuyên viên SEO", CATALOG, true);
        assertThat(body).containsEntry("model", "gemini-3.5-flash-lite").containsEntry("temperature", 0.2)
                .containsEntry("max_tokens", 4096).containsEntry("reasoning_effort", "none")
                .containsKey("response_format");
        assertThat(body.get("messages").toString())
                .contains("seo | SEO (tối ưu công cụ tìm kiếm)", "<json_schema>", "weeksToWorking", "<jd>");
    }

    @Test
    void parsesJsonEvenInsideMarkdownFence() {
        JdExtraction x = extractor("", "m").parse("```json\n" + EXTRACTION + "\n```");
        assertThat(x.occupation().titleInJd()).isEqualTo("Chuyên viên SEO");
        assertThat(x.skills()).singleElement().satisfies(s -> {
            assertThat(s.code()).isEqualTo("seo");
            assertThat(s.essential()).isFalse();
        });
    }

    @Test
    void callsChatCompletionsWithBearerKey() throws IOException {
        List<String> requests = new ArrayList<>();
        AtomicReference<String> auth = new AtomicReference<>();
        HttpServer server = fakeApi(requests, auth, 200, completion(EXTRACTION, "stop"));
        try {
            Optional<JdExtraction> result = extractor(url(server) + "/", "gemini-3.5-flash-lite")
                    .extract("Tuyển chuyên viên SEO", CATALOG);
            assertThat(result).hasValueSatisfying(x -> assertThat(x.occupation().code()).isEqualTo("seo-specialist"));
            assertThat(auth.get()).isEqualTo("Bearer sk-test");
            assertThat(requests).singleElement().asString()
                    .contains("\"model\":\"gemini-3.5-flash-lite\"", "\"reasoning_effort\":\"none\"",
                            "\"type\":\"json_schema\"", "Tuyển chuyên viên SEO");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void retriesWithoutJsonSchemaWhenProviderRejectsIt() throws IOException {
        List<String> requests = new ArrayList<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/chat/completions", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            requests.add(body);
            boolean schema = body.contains("response_format");
            respond(exchange, schema ? 400 : 200, schema
                    ? "{\"error\":{\"message\":\"Unknown parameter: response_format.json_schema\"}}"
                    : completion(EXTRACTION, "stop"));
        });
        server.start();
        try {
            OpenAiCompatibleJdExtractor extractor = extractor(url(server), "m");
            assertThat(extractor.extract("JD 1", CATALOG)).isPresent();
            assertThat(extractor.extract("JD 2", CATALOG)).isPresent();
            assertThat(requests).hasSize(3);
            assertThat(requests.get(2)).doesNotContain("response_format");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void truncatedOrFailedResponsesGiveEmptyResult() throws IOException {
        for (HttpServer server : List.of(
                fakeApi(new ArrayList<>(), new AtomicReference<>(), 200, completion("{\"occupation\":", "length")),
                fakeApi(new ArrayList<>(), new AtomicReference<>(), 200, completion("không phải JSON", "stop")),
                fakeApi(new ArrayList<>(), new AtomicReference<>(), 401, "{\"error\":{\"message\":\"bad key\"}}"))) {
            try {
                assertThat(extractor(url(server), "m").extract("JD", CATALOG)).isEmpty();
            } finally {
                server.stop(0);
            }
        }
    }

    private static String completion(String content, String finishReason) {
        String escaped = content.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
        return """
                {"id":"chatcmpl-test","object":"chat.completion","model":"m",
                 "choices":[{"index":0,"message":{"role":"assistant","content":"%s"},"finish_reason":"%s"}],
                 "usage":{"prompt_tokens":120,"completion_tokens":40,"total_tokens":160}}
                """.formatted(escaped, finishReason);
    }

    private static HttpServer fakeApi(List<String> requests, AtomicReference<String> auth, int status, String body)
            throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/chat/completions", exchange -> {
            requests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            respond(exchange, status, body);
        });
        server.start();
        return server;
    }

    private static void respond(com.sun.net.httpserver.HttpExchange exchange, int status, String body)
            throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private static String url(HttpServer server) {
        return "http://localhost:" + server.getAddress().getPort();
    }
}
