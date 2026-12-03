/**
 * Adapter AI của module analysis: {@code ClaudeJdExtractor} hiện thực
 * {@link com.goatcompass.analysis.application.port.JdExtractionPort} bằng Claude (Anthropic Java SDK, structured
 * outputs). Cấu hình {@code app.ai.anthropic.*}; không có API key thì tắt.
 */
package com.goatcompass.analysis.infrastructure.ai;
