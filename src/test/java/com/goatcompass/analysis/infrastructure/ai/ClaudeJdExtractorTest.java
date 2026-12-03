package com.goatcompass.analysis.infrastructure.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.goatcompass.analysis.domain.model.valueobject.JdExtraction;
import com.goatcompass.taxonomy.api.TaxonomyApi.CatalogDigest;
import com.goatcompass.taxonomy.api.TaxonomyApi.DigestEntry;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/** Không gọi API thật: kiểm tra cấu hình tắt/bật, prompt danh mục, schema và đọc JSON trả về. */
class ClaudeJdExtractorTest {
    private static final CatalogDigest CATALOG = new CatalogDigest(
            List.of(new DigestEntry("marketing", "Marketing", "Marketing")),
            List.of(new DigestEntry("seo-specialist", "Chuyên viên SEO", "SEO Specialist")),
            List.of(new DigestEntry("seo", "SEO (tối ưu công cụ tìm kiếm)", "Search Engine Optimization")),
            List.of());

    private static ClaudeJdExtractor extractor(String apiKey) {
        return new ClaudeJdExtractor(apiKey, "claude-sonnet-5-5", 16000, "medium", 90, true, "");
    }

    @Test
    void disabledWithoutApiKey() {
        ClaudeJdExtractor extractor = extractor(" ");
        assertThat(extractor.isEnabled()).isFalse();
        assertThat(extractor.extract("JD", CATALOG)).isEmpty();
    }

    @Test
    void buildsRequestWithCatalogSchemaAndFallback() {
        ClaudeJdExtractor extractor = extractor("sk-test");
        try {
            String body = extractor.request("Tuyển chuyên viên SEO", CATALOG)._body().toString();
            assertThat(body).contains("claude-sonnet-5-5", "seo | SEO (tối ưu công cụ tìm kiếm)", "<jd>",
                    "json_schema", "weeksToWorking", "medium", "fallbacks");
        } finally {
            extractor.close();
        }
    }

    @Test
    void catalogTextListsEverySection() {
        assertThat(ClaudeJdExtractor.catalogText(CATALOG))
                .contains("## JOB FAMILIES", "marketing | Marketing | Marketing", "## OCCUPATIONS", "## SKILLS",
                        "## CREDENTIALS");
    }

    @Test
    void parsesStructuredOutput() {
        ClaudeJdExtractor extractor = extractor("");
        JdExtraction x = extractor.parse("""
                {"occupation":{"code":"","nameVi":"Quản lý cửa hàng","nameEn":"Store Manager",
                  "titleInJd":"Branch Manager","jobFamilyCode":"","jobFamilyNameVi":"Bán lẻ",
                  "jobFamilyNameEn":"Retail","evidence":"Branch Manager"},
                 "skills":[{"code":"seo","nameVi":"SEO","nameEn":"SEO","kind":"TECHNICAL","weeksToWorking":6,
                  "level":2,"essential":false,"evidence":"biết SEO"}],
                 "credentials":[]}
                """);
        assertThat(x.occupation().titleInJd()).isEqualTo("Branch Manager");
        assertThat(x.skills()).singleElement().satisfies(s -> {
            assertThat(s.code()).isEqualTo("seo");
            assertThat(s.essential()).isFalse();
        });
        assertThat(x.credentials()).isEmpty();
    }

    @Test
    void callsMessagesApiThroughSdkAndReadsResult() throws IOException {
        String extraction = """
                {"occupation":{"code":"seo-specialist","nameVi":"","nameEn":"","titleInJd":"Chuyên viên SEO",
                 "jobFamilyCode":"","jobFamilyNameVi":"","jobFamilyNameEn":"","evidence":"Tuyển chuyên viên SEO"},
                 "skills":[],"credentials":[]}""";
        AtomicReference<String> request = new AtomicReference<>();
        AtomicReference<String> beta = new AtomicReference<>();
        HttpServer server = fakeApi(200, message(extraction, "end_turn"), request, beta);
        ClaudeJdExtractor extractor = new ClaudeJdExtractor("sk-test", "claude-sonnet-5-5", 16000, "medium", 10, true,
                "http://localhost:" + server.getAddress().getPort());
        try {
            Optional<JdExtraction> result = extractor.extract("Tuyển chuyên viên SEO", CATALOG);
            assertThat(result).hasValueSatisfying(x -> assertThat(x.occupation().code()).isEqualTo("seo-specialist"));
            assertThat(beta.get()).contains(ClaudeJdExtractor.SERVER_FALLBACK_BETA);
            assertThat(request.get()).contains("\"fallbacks\":\"default\"", "\"effort\":\"medium\"",
                    "\"type\":\"json_schema\"", "\"cache_control\"", "Tuyển chuyên viên SEO");
        } finally {
            extractor.close();
            server.stop(0);
        }
    }

    @Test
    void refusalAndApiErrorsGiveEmptyResult() throws IOException {
        for (HttpServer server : List.of(
                fakeApi(200, message("", "refusal"), new AtomicReference<>(), new AtomicReference<>()),
                fakeApi(400, "{\"type\":\"error\",\"error\":{\"type\":\"invalid_request_error\",\"message\":\"x\"}}",
                        new AtomicReference<>(), new AtomicReference<>()))) {
            ClaudeJdExtractor extractor = new ClaudeJdExtractor("sk-test", "claude-sonnet-5-5", 16000, "medium", 10,
                    true, "http://localhost:" + server.getAddress().getPort());
            try {
                assertThat(extractor.extract("JD", CATALOG)).isEmpty();
            } finally {
                extractor.close();
                server.stop(0);
            }
        }
    }

    private static String message(String text, String stopReason) {
        String escaped = text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
        return """
                {"id":"msg_test","type":"message","role":"assistant","model":"claude-sonnet-5-5",
                 "content":[{"type":"text","text":"%s"}],"stop_reason":"%s","stop_sequence":null,
                 "usage":{"input_tokens":120,"output_tokens":40,"cache_creation_input_tokens":0,"cache_read_input_tokens":0}}
                """.formatted(escaped, stopReason);
    }

    private static HttpServer fakeApi(
            int status, String body, AtomicReference<String> request, AtomicReference<String> beta
    ) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/v1/messages", exchange -> {
            request.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            beta.set(exchange.getRequestHeaders().getFirst("anthropic-beta"));
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        return server;
    }
}
