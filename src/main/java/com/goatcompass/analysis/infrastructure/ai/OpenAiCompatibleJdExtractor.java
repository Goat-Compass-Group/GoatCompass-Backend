package com.goatcompass.analysis.infrastructure.ai;

import com.goatcompass.analysis.application.port.JdExtractionPort;
import com.goatcompass.analysis.domain.model.valueobject.JdExtraction;
import com.goatcompass.taxonomy.api.TaxonomyApi.CatalogDigest;
import com.goatcompass.taxonomy.api.TaxonomyApi.DigestEntry;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Slf4j
@Component
class OpenAiCompatibleJdExtractor implements JdExtractionPort {
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);

    private final RestClient restClient;
    private final String model;
    private final double temperature;
    private final int maxTokens;
    private final String reasoningEffort;
    private final AtomicBoolean sendJsonSchema = new AtomicBoolean(true);
    private final JsonMapper json = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    OpenAiCompatibleJdExtractor(
            @Value("${app.ai.llm.base-url}") String baseUrl,
            @Value("${app.ai.llm.api-key}") String apiKey,
            @Value("${app.ai.llm.model}") String model,
            @Value("${app.ai.llm.temperature}") double temperature,
            @Value("${app.ai.llm.timeout-seconds}") long timeoutSeconds,
            @Value("${app.ai.llm.max-tokens}") int maxTokens,
            @Value("${app.ai.llm.reasoning-effort}") String reasoningEffort
    ) {
        boolean enabled = !isBlank(baseUrl) && !isBlank(model);
        this.restClient = enabled ? restClient(baseUrl.strip(), apiKey, timeoutSeconds) : null;
        this.model = isBlank(model) ? "" : model.strip();
        this.temperature = temperature;
        this.maxTokens = maxTokens;
        this.reasoningEffort = isBlank(reasoningEffort) ? "" : reasoningEffort.strip().toLowerCase(Locale.ROOT);
        if (!enabled) {
            log.info("Chưa cấu hình app.ai.llm.base-url / app.ai.llm.model: phân tích JD chỉ dò từ điển");
        }
    }

    private static RestClient restClient(String baseUrl, String apiKey, long timeoutSeconds) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
        factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
        RestClient.Builder builder = RestClient.builder()
                .requestFactory(factory)
                .baseUrl(baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl);
        if (!isBlank(apiKey)) {
            builder.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey.strip());
        }
        return builder.build();
    }

    @Override
    public boolean isEnabled() {
        return restClient != null;
    }

    @Override
    public Optional<JdExtraction> extract(String jdText, CatalogDigest catalog) {
        if (restClient == null) {
            return Optional.empty();
        }
        long started = System.nanoTime();
        try {
            JsonNode response = call(jdText, catalog);
            JsonNode choice = response.path("choices").path(0);
            String finishReason = choice.path("finish_reason").asString("");
            JsonNode usage = response.path("usage");
            log.info("LLM đọc JD: {} ms, model {}, token vào {}, token ra {}, finish {}",
                    (System.nanoTime() - started) / 1_000_000, model, usage.path("prompt_tokens").asInt(-1),
                    usage.path("completion_tokens").asInt(-1), finishReason);
            if ("length".equals(finishReason)) {
                log.warn("LLM bị cắt vì hết max_tokens ({}): tăng app.ai.llm.max-tokens", maxTokens);
                return Optional.empty();
            }
            String content = choice.path("message").path("content").asString("");
            if (content.isBlank()) {
                log.warn("LLM không trả nội dung (finish {})", finishReason);
                return Optional.empty();
            }
            return Optional.of(parse(content));
        } catch (RestClientResponseException e) {
            log.warn("LLM trả lỗi {}: {}", e.getStatusCode().value(), abbreviate(e.getResponseBodyAsString()));
        } catch (RestClientException | JacksonException e) {
            log.warn("Không đọc được JD bằng LLM ({}): {}", e.getClass().getSimpleName(), e.getMessage());
        }
        return Optional.empty();
    }

    private JsonNode call(String jdText, CatalogDigest catalog) {
        boolean withSchema = sendJsonSchema.get();
        try {
            return post(requestBody(jdText, catalog, withSchema));
        } catch (RestClientResponseException e) {
            if (!withSchema || e.getStatusCode().value() != HttpStatus.BAD_REQUEST.value()
                    || !mentionsResponseFormat(e.getResponseBodyAsString())) {
                throw e;
            }
            sendJsonSchema.set(false);
            log.warn("Nhà cung cấp LLM không nhận response_format json_schema, từ nay chỉ dựa vào schema trong prompt");
            return post(requestBody(jdText, catalog, false));
        }
    }

    private JsonNode post(Map<String, Object> body) {
        String response = restClient.post()
                .uri("/chat/completions")
                .contentType(MediaType.APPLICATION_JSON)
                .body(json.writeValueAsString(body))
                .retrieve()
                .body(String.class);
        return json.readTree(response == null ? "{}" : response);
    }

    Map<String, Object> requestBody(String jdText, CatalogDigest catalog, boolean withSchema) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("temperature", temperature);
        body.put("max_tokens", maxTokens);
        if (!reasoningEffort.isEmpty()) {
            body.put("reasoning_effort", reasoningEffort);
        }
        body.put("messages", List.of(
                Map.of("role", "system", "content", systemPrompt(catalog)),
                Map.of("role", "user", "content", "<jd>\n" + jdText + "\n</jd>")));
        if (withSchema) {
            body.put("response_format", Map.of(
                    "type", "json_schema",
                    "json_schema", Map.of("name", "jd_extraction", "strict", true,
                            "schema", JdExtractionPrompt.schema())));
        }
        return body;
    }

    String systemPrompt(CatalogDigest catalog) {
        return JdExtractionPrompt.INSTRUCTIONS + "\n\n" + catalogText(catalog)
                + "\n\n<json_schema>\n" + json.writeValueAsString(JdExtractionPrompt.schema()) + "\n</json_schema>";
    }

    /** Đọc JSON model trả về; bỏ qua rào {@code ```json} hay chữ thừa quanh object nếu model lỡ thêm vào. */
    JdExtraction parse(String content) {
        int start = content.indexOf('{');
        int end = content.lastIndexOf('}');
        String object = start >= 0 && end > start ? content.substring(start, end + 1) : content;
        return json.readValue(object, JdExtraction.class);
    }

    static String catalogText(CatalogDigest catalog) {
        return "<catalog>\n"
                + section("JOB FAMILIES", catalog.jobFamilies())
                + section("OCCUPATIONS", catalog.occupations())
                + section("SKILLS", catalog.skills())
                + section("CREDENTIALS", catalog.credentials())
                + "</catalog>";
    }

    private static String section(String title, List<DigestEntry> entries) {
        return "## " + title + " (code | Vietnamese name | English name)\n"
                + entries.stream().map(e -> e.code() + " | " + e.nameVi() + " | " + e.nameEn())
                .collect(Collectors.joining("\n"))
                + "\n\n";
    }

    private static boolean mentionsResponseFormat(String errorBody) {
        String lower = errorBody == null ? "" : errorBody.toLowerCase(Locale.ROOT);
        return lower.contains("response_format") || lower.contains("json_schema") || lower.contains("schema");
    }

    private static String abbreviate(String text) {
        return text == null || text.length() <= 500 ? text : text.substring(0, 500) + "…";
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
