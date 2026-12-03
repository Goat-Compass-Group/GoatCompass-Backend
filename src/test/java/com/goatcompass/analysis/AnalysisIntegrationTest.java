package com.goatcompass.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.goatcompass.TestcontainersConfiguration;
import com.goatcompass.analysis.application.port.JdExtractionPort;
import com.goatcompass.analysis.domain.model.valueobject.JdExtraction;
import com.goatcompass.identity.application.port.EmailNotificationPort;
import com.goatcompass.importer.application.service.DataImportService;
import com.goatcompass.support.TestAccounts;
import com.goatcompass.support.TestAccounts.LoggedIn;
import com.goatcompass.taxonomy.api.TaxonomyApi;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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

/**
 * Phân tích JD trên bộ taxonomy thật: dò từ điển (AI tắt) và gộp kết quả AI (port AI được mock), kể cả việc tự thêm
 * mục chưa kiểm duyệt, lọc trùng và công khai sau đủ số người gặp.
 */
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

    @Autowired
    TaxonomyApi taxonomy;

    @MockitoBean
    EmailNotificationPort emailNotification;

    @MockitoBean
    JdExtractionPort extractor;

    private LoggedIn user;

    @BeforeEach
    void loadTaxonomyAndLogin() throws Exception {
        dataImport.importTaxonomy(false);
        user = TestAccounts.registerAndLogin(mvc, emailNotification);
    }

    @Test
    void requiresLogin() throws Exception {
        mvc.perform(post("/api/v1/analysis/jd").contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"SEO\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void detectsOccupationAndSkillsWithOccupationLevels() throws Exception {
        analyze(JD, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ai").value("DISABLED"))
                .andExpect(jsonPath("$.data.credentials", hasSize(0)))
                .andExpect(jsonPath("$.data.occupation.code").value("performance-marketing-specialist"))
                .andExpect(jsonPath("$.data.occupation.candidate").value(false))
                .andExpect(jsonPath("$.data.occupation.evidence").value(startsWith("Tuyển dụng: Nhân viên chạy quảng cáo")))
                .andExpect(jsonPath("$.data.detectedOccupations[*].code").value(hasItem("performance-marketing-specialist")))
                .andExpect(jsonPath("$.data.skills[*].code").value(hasItems(
                        "paid-advertising", "meta-ads", "google-ads", "conversion-tracking", "marketing-reporting",
                        "spreadsheet-excel", "seo")))
                .andExpect(jsonPath("$.data.skills[?(@.code=='meta-ads')].level").value(contains(3)))
                .andExpect(jsonPath("$.data.skills[?(@.code=='meta-ads')].levelSource").value(contains("OCCUPATION")))
                .andExpect(jsonPath("$.data.skills[?(@.code=='meta-ads')].essential").value(contains(true)))
                .andExpect(jsonPath("$.data.skills[?(@.code=='meta-ads')].candidate").value(contains(false)))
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

    @Test
    void aiFailureFallsBackToDictionary() throws Exception {
        when(extractor.isEnabled()).thenReturn(true);
        when(extractor.extract(anyString(), any())).thenReturn(Optional.empty());

        analyze(JD + "\n(AI lỗi)", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ai").value("FAILED"))
                .andExpect(jsonPath("$.data.skills[*].code").value(hasItems("meta-ads", "seo")));
    }

    private static final String STORE_JD = """
            BARTELS tuyển Branch Manager (Quản lý chi nhánh)
            - Quản lý đội ngũ nhân viên ca, phân ca và đào tạo nhân viên mới.
            - Theo dõi doanh thu, chi phí và tồn kho của cửa hàng.
            - Sử dụng thành thạo Excel để làm báo cáo.
            - Ưu tiên ứng viên biết SEO.
            - Tốt nghiệp Cao đẳng trở lên, ít nhất 2 năm kinh nghiệm quản lý cửa hàng F&B.
            """;

    private static JdExtraction storeExtraction() {
        return new JdExtraction(
                new JdExtraction.Occupation("", "Quản lý cửa hàng F&B", "F&B Store Manager", "Branch Manager",
                        "", "Bán lẻ & F&B", "Retail & F&B", "BARTELS tuyển Branch Manager (Quản lý chi nhánh)"),
                List.of(
                        new JdExtraction.Skill("", "Quản lý nhân sự cửa hàng", "Store staff management", "SOFT",
                                12, 3, true, "Quản lý đội ngũ nhân viên ca, phân ca và đào tạo nhân viên mới."),
                        new JdExtraction.Skill("", "Quản lý doanh thu và chi phí", "Revenue and cost control",
                                "TECHNICAL", 8, 3, true, "Theo dõi doanh thu, chi phí và tồn kho của cửa hàng."),
                        new JdExtraction.Skill("spreadsheet-excel", "Excel / Google Sheets",
                                "Spreadsheets (Excel, Google Sheets)", "TOOL", 3, 3, true,
                                "Sử dụng thành thạo Excel để làm báo cáo."),
                        // Không có mã nhưng trùng tên kỹ năng có sẵn: lọc trùng, không tạo mới
                        new JdExtraction.Skill("", "SEO (tối ưu công cụ tìm kiếm)", "Search Engine Optimization",
                                "TECHNICAL", 6, 2, false, "Ưu tiên ứng viên biết SEO."),
                        // Câu trích không có trong JD: bị loại
                        new JdExtraction.Skill("", "Lập trình Java", "Java programming", "TECHNICAL", 20, 3, true,
                                "Thành thạo lập trình Java")),
                List.of(new JdExtraction.Credential("", "Bằng Cao đẳng trở lên", "College degree or higher",
                        "DEGREE", true, "Tốt nghiệp Cao đẳng trở lên")));
    }

    @Test
    void aiResultAddsCandidatesWithoutDuplicatesAndPublishesAfterThreeUsers() throws Exception {
        when(extractor.isEnabled()).thenReturn(true);
        when(extractor.extract(anyString(), any())).thenReturn(Optional.of(storeExtraction()));

        String first = analyze(STORE_JD, null, user.access())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ai").value("USED"))
                .andExpect(jsonPath("$.data.occupation.code").value("f-b-store-manager"))
                .andExpect(jsonPath("$.data.occupation.candidate").value(true))
                .andExpect(jsonPath("$.data.detectedOccupations[0].code").value("f-b-store-manager"))
                .andExpect(jsonPath("$.data.skills[*].code").value(hasItems(
                        "store-staff-management", "revenue-and-cost-control", "spreadsheet-excel", "seo")))
                .andExpect(jsonPath("$.data.skills[*].code").value(not(hasItem("java-programming"))))
                .andExpect(jsonPath("$.data.skills[0].code").value("store-staff-management"))
                .andExpect(jsonPath("$.data.skills[?(@.code=='store-staff-management')].candidate").value(contains(true)))
                .andExpect(jsonPath("$.data.skills[?(@.code=='store-staff-management')].levelSource").value(contains("JD")))
                .andExpect(jsonPath("$.data.skills[?(@.code=='store-staff-management')].level").value(contains(3)))
                .andExpect(jsonPath("$.data.skills[?(@.code=='spreadsheet-excel')].candidate").value(contains(false)))
                .andExpect(jsonPath("$.data.skills[?(@.code=='spreadsheet-excel')].levelSource").value(contains("JD")))
                .andExpect(jsonPath("$.data.skills[?(@.code=='seo')].candidate").value(contains(false)))
                .andExpect(jsonPath("$.data.skills[?(@.code=='seo')].essential").value(contains(false)))
                .andExpect(jsonPath("$.data.credentials[0].code").value("college-degree-or-higher"))
                .andExpect(jsonPath("$.data.credentials[0].kind").value("DEGREE"))
                .andExpect(jsonPath("$.data.credentials[0].required").value(true))
                .andExpect(jsonPath("$.data.credentials[0].candidate").value(true))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(JsonPath.<List<String>>read(first, "$.data.skills[*].code")).doesNotHaveDuplicates();

        // Chưa kiểm duyệt: không hiện ở trang duyệt
        mvc.perform(get("/api/v1/taxonomy/skills/store-staff-management")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/taxonomy/occupations/f-b-store-manager")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/taxonomy/skills").param("q", "Store staff"))
                .andExpect(jsonPath("$.data", hasSize(0)));

        // Cùng người phân tích lại: không tạo trùng, không tính thêm lượt
        analyze(STORE_JD + " ", null, user.access()).andExpect(status().isOk());
        LoggedIn second = TestAccounts.registerAndLogin(mvc, emailNotification);
        analyze(STORE_JD, null, second.access())
                .andExpect(jsonPath("$.data.occupation.code").value("f-b-store-manager"))
                .andExpect(jsonPath("$.data.skills[?(@.code=='store-staff-management')].candidate").value(contains(true)));
        assertThat(taxonomy.catalogDigest().skills())
                .filteredOn(e -> e.nameEn().equals("Store staff management")).hasSize(1);
        assertThat(taxonomy.catalogDigest().occupations())
                .filteredOn(e -> e.nameEn().equals("F&B Store Manager")).hasSize(1);

        // Người thứ ba: đủ 3 người khác nhau → công khai cả nghề, lĩnh vực mới và kỹ năng mới
        LoggedIn third = TestAccounts.registerAndLogin(mvc, emailNotification);
        analyze(STORE_JD, null, third.access()).andExpect(status().isOk());
        analyze(STORE_JD, null, third.access())
                .andExpect(jsonPath("$.data.occupation.candidate").value(false))
                .andExpect(jsonPath("$.data.skills[?(@.code=='store-staff-management')].candidate").value(contains(false)));
        mvc.perform(get("/api/v1/taxonomy/skills/store-staff-management")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/taxonomy/occupations/f-b-store-manager"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.jobFamily.code").value("retail-f-b"));

        // Nhập lại YAML: mục tự thêm không bị coi là "đã xoá khỏi YAML"
        dataImport.importTaxonomy(false);
    }

    private ResultActions analyze(String text, String occupationCode) throws Exception {
        return analyze(text, occupationCode, user.access());
    }

    private ResultActions analyze(String text, String occupationCode, Cookie access) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("text", text);
        body.put("occupationCode", occupationCode);
        return mvc.perform(post("/api/v1/analysis/jd").cookie(access).contentType(MediaType.APPLICATION_JSON)
                .content(JsonMapper.builder().build().writeValueAsString(body)));
    }
}
