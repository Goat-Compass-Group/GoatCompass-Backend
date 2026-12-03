/**
 * Adapter AI của module analysis: {@code OpenAiCompatibleJdExtractor} hiện thực
 * {@link com.goatcompass.analysis.application.port.JdExtractionPort} bằng LLM qua API tương thích OpenAI
 * ({@code /chat/completions}, giống GoatSports ai-service). Cấu hình {@code app.ai.llm.*}; thiếu base-url hoặc model
 * thì tắt.
 */
package com.goatcompass.analysis.infrastructure.ai;
