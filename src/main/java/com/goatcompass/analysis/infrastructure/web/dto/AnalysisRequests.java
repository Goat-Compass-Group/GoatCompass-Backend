package com.goatcompass.analysis.infrastructure.web.dto;

import com.goatcompass.analysis.application.service.JdAnalysisService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AnalysisRequests {
    private AnalysisRequests() {
    }

    public record AnalyzeJdRequest(
            @NotBlank(message = "Hãy dán nội dung JD")
            @Size(max = JdAnalysisService.MAX_TEXT_LENGTH, message = "JD dài quá 20000 ký tự") String text,
            @Size(max = 100) String occupationCode
    ) {
    }
}
