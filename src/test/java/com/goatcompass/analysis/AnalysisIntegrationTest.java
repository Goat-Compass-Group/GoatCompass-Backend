package com.goatcompass.analysis;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.goatcompass.TestcontainersConfiguration;
import com.goatcompass.importer.application.service.DataImportService;
import com.goatcompass.identity.application.port.EmailNotificationPort;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Phân tích JD bằng từ điển trên bộ taxonomy thật (không cần đăng nhập). */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AnalysisIntegrationTest {
    private static final String JD = """
            Tuyển dụng: Nhân viên chạy quảng cáo
            Mô tả công việc:
            - Lên kế hoạch và chạy quảng cáo Facebook, Google Ads cho các sản phẩm của công ty.
            - Gắn pixel, theo dõi chuyển đổi và làm báo cáo hiệu quả quảng cáo hàng tuần.
            Yêu cầu:
            - Sử dụng thành thạo Excel.
            - Ưu tiên ứng viên biết SEO.
            """;

    @Autowired
    MockMvc mvc;

    @Autowired
    DataImportService dataImport;

    @MockitoBean
    EmailNotificationPort emailNotification;

    @BeforeEach
    void loadTaxonomy() throws Exception {
        dataImport.importTaxonomy(false);
    }

    @Test
    void detectsOccupationAndSkillsWithOccupationLevels() throws Exception {
        analyze(JD, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.occupation.code").value("performance-marketing-specialist"))
                .andExpect(jsonPath("$.data.occupation.evidence").value(startsWith("Tuyển dụng: Nhân viên chạy quảng cáo")))
                .andExpect(jsonPath("$.data.detectedOccupations[*].code").value(hasItem("performance-marketing-specialist")))
                .andExpect(jsonPath("$.data.skills[*].code").value(hasItems(
                        "paid-advertising", "meta-ads", "google-ads", "conversion-tracking", "marketing-reporting",
                        "spreadsheet-excel", "seo")))
                .andExpect(jsonPath("$.data.skills[?(@.code=='meta-ads')].level").value(contains(3)))
                .andExpect(jsonPath("$.data.skills[?(@.code=='meta-ads')].levelSource").value(contains("OCCUPATION")))
                .andExpect(jsonPath("$.data.skills[?(@.code=='meta-ads')].essential").value(contains(true)))
                .andExpect(jsonPath("$.data.skills[?(@.code=='meta-ads')].evidence[0]")
                        .value(contains(startsWith("Lên kế hoạch và chạy quảng cáo Facebook"))))
                // SEO không thuộc nghề Performance Marketing: mức mặc định "Làm được việc"
                .andExpect(jsonPath("$.data.skills[?(@.code=='seo')].level").value(contains(2)))
                .andExpect(jsonPath("$.data.skills[?(@.code=='seo')].levelSource").value(contains("DEFAULT")))
                .andExpect(jsonPath("$.data.skills[?(@.code=='seo')].essential").value(contains(false)));
    }

    @Test
    void chosenOccupationDecidesTheLevels() throws Exception {
        analyze(JD, "seo-specialist")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.occupation.code").value("seo-specialist"))
                .andExpect(jsonPath("$.data.occupation.evidence").value(nullValue()))
                .andExpect(jsonPath("$.data.skills[?(@.code=='seo')].level").value(contains(3)))
                .andExpect(jsonPath("$.data.skills[?(@.code=='seo')].levelSource").value(contains("OCCUPATION")))
                .andExpect(jsonPath("$.data.skills[?(@.code=='meta-ads')].levelSource").value(contains("DEFAULT")));
    }

    @Test
    void textWithoutKnownTermsGivesEmptyResult() throws Exception {
        analyze("Công ty tuyển bảo vệ ca đêm, chăm chỉ, trung thực.", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.occupation").value(nullValue()))
                .andExpect(jsonPath("$.data.detectedOccupations", hasSize(0)))
                .andExpect(jsonPath("$.data.skills", hasSize(0)))
                .andExpect(jsonPath("$.data.segmentCount").value(1));
    }

    @Test
    void rejectsBlankTooLongAndUnknownOrHiddenOccupation() throws Exception {
        analyze("   ", null).andExpect(status().isBadRequest());
        analyze("a".repeat(20_001), null).andExpect(status().isBadRequest());
        analyze(JD, "khong-co-nghe-nay").andExpect(status().isNotFound());
        // Kế toán đang DRAFT: không hiện, không dùng để so
        analyze(JD, "general-accountant").andExpect(status().isNotFound());
        analyze("Tuyển kế toán tổng hợp, thành thạo Excel", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.detectedOccupations[*].code").value(not(hasItem("general-accountant"))));
    }

    private ResultActions analyze(String text, String occupationCode) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("text", text);
        body.put("occupationCode", occupationCode);
        return mvc.perform(post("/api/v1/analysis/jd").contentType(MediaType.APPLICATION_JSON)
                .content(JsonMapper.builder().build().writeValueAsString(body)));
    }
}
