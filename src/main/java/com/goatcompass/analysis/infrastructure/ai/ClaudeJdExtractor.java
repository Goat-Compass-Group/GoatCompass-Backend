package com.goatcompass.analysis.infrastructure.ai;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.CacheControlEphemeral;
import com.anthropic.models.messages.JsonOutputFormat;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.TextBlock;
import com.anthropic.models.messages.TextBlockParam;
import com.goatcompass.analysis.application.port.JdExtractionPort;
import com.goatcompass.analysis.domain.model.valueobject.JdExtraction;
import com.goatcompass.taxonomy.api.TaxonomyApi.CatalogDigest;
import com.goatcompass.taxonomy.api.TaxonomyApi.DigestEntry;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

@Slf4j
@Component
class ClaudeJdExtractor implements JdExtractionPort {
    static final String SERVER_FALLBACK_BETA = "server-side-fallback-2026-07-01";

    private final AnthropicClient client;
    private final String model;
    private final long maxTokens;
    private final OutputConfig.Effort effort;
    private final boolean serverFallback;
    private final JsonMapper json = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    ClaudeJdExtractor(
            @Value("${app.ai.anthropic.api-key:}") String apiKey,
            @Value("${app.ai.anthropic.model:claude-sonnet-5-5}") String model,
            @Value("${app.ai.anthropic.max-tokens:16000}") long maxTokens,
            @Value("${app.ai.anthropic.effort:medium}") String effort,
            @Value("${app.ai.anthropic.timeout-seconds:90}") long timeoutSeconds,
            @Value("${app.ai.anthropic.server-fallback:true}") boolean serverFallback,
            @Value("${app.ai.anthropic.base-url:}") String baseUrl
    ) {
        this.client = apiKey == null || apiKey.isBlank() ? null : client(apiKey.strip(), baseUrl, timeoutSeconds);
        this.model = model;
        this.maxTokens = maxTokens;
        this.effort = OutputConfig.Effort.of(effort.strip().toLowerCase(java.util.Locale.ROOT));
        this.serverFallback = serverFallback;
        if (client == null) {
            log.info("Chưa cấu hình app.ai.anthropic.api-key: phân tích JD chỉ dò từ điển");
        }
    }

    /** @param baseUrl để trống = API thật; chỉ đặt khi kiểm thử với server giả */
    private static AnthropicClient client(String apiKey, String baseUrl, long timeoutSeconds) {
        AnthropicOkHttpClient.Builder builder = AnthropicOkHttpClient.builder()
                .apiKey(apiKey)
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .maxRetries(2);
        if (baseUrl != null && !baseUrl.isBlank()) {
            builder.baseUrl(baseUrl.strip());
        }
        return builder.build();
    }

    @Override
    public boolean isEnabled() {
        return client != null;
    }

    @Override
    public Optional<JdExtraction> extract(String jdText, CatalogDigest catalog) {
        if (client == null) {
            return Optional.empty();
        }
        long started = System.nanoTime();
        try {
            Message message = client.messages().create(request(jdText, catalog));
            log.info("Claude đọc JD: {} ms, token vào {} (cache đọc {}, cache ghi {}), token ra {}, stop {}",
                    (System.nanoTime() - started) / 1_000_000, message.usage().inputTokens(),
                    message.usage().cacheReadInputTokens().orElse(0L),
                    message.usage().cacheCreationInputTokens().orElse(0L), message.usage().outputTokens(),
                    message.stopReason().map(StopReason::toString).orElse("?"));
            if (message.stopReason().filter(StopReason.REFUSAL::equals).isPresent()) {
                log.warn("Claude từ chối đọc JD");
                return Optional.empty();
            }
            return Optional.of(parse(text(message)));
        } catch (RuntimeException e) {
            log.warn("Không đọc được JD bằng Claude ({}): {}", e.getClass().getSimpleName(), e.getMessage());
            return Optional.empty();
        }
    }

    MessageCreateParams request(String jdText, CatalogDigest catalog) {
        MessageCreateParams.Builder builder = MessageCreateParams.builder()
                .model(model)
                .maxTokens(maxTokens)
                .systemOfTextBlockParams(List.of(
                        TextBlockParam.builder().text(JdExtractionPrompt.INSTRUCTIONS).build(),
                        TextBlockParam.builder().text(catalogText(catalog))
                                .cacheControl(CacheControlEphemeral.builder().build())
                                .build()))
                .outputConfig(OutputConfig.builder()
                        .effort(effort)
                        .format(JsonOutputFormat.builder()
                                .schema(JsonOutputFormat.Schema.builder()
                                        .putAllAdditionalProperties(JdExtractionPrompt.schema())
                                        .build())
                                .build())
                        .build())
                .addUserMessage("<jd>\n" + jdText + "\n</jd>");
        if (serverFallback) {
            builder.putAdditionalHeader("anthropic-beta", SERVER_FALLBACK_BETA)
                    .putAdditionalBodyProperty("fallbacks", JsonValue.from("default"));
        }
        return builder.build();
    }

    JdExtraction parse(String responseText) {
        return json.readValue(responseText, JdExtraction.class);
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

    private static String text(Message message) {
        return message.content().stream()
                .flatMap(block -> block.text().stream())
                .map(TextBlock::text)
                .collect(Collectors.joining());
    }

    @PreDestroy
    void close() {
        if (client != null) {
            client.close();
        }
    }
}
