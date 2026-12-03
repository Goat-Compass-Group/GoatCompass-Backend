package com.goatcompass.analysis.infrastructure.web.controller;

import com.goatcompass.analysis.application.query.AnalysisViews.AnalyzeJdQuery;
import com.goatcompass.analysis.application.query.AnalysisViews.JdAnalysisView;
import com.goatcompass.analysis.application.service.JdAnalysisService;
import com.goatcompass.analysis.infrastructure.web.dto.AnalysisRequests.AnalyzeJdRequest;
import com.goatcompass.shared.application.exception.ServiceException;
import com.goatcompass.shared.infrastructure.security.SecurityContextHelper;
import com.goatcompass.shared.infrastructure.web.annotation.ApiMessage;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/analysis")
@RequiredArgsConstructor
public class AnalysisController {
    private final JdAnalysisService jdAnalysisService;
    private final SecurityContextHelper securityContextHelper;

    @PostMapping("/jd")
    @ApiMessage("Đã phân tích JD")
    public JdAnalysisView analyzeJd(@Valid @RequestBody AnalyzeJdRequest request) throws ServiceException {
        return jdAnalysisService.analyze(new AnalyzeJdQuery(request.text(), request.occupationCode(),
                securityContextHelper.requireCurrentUserId()));
    }
}