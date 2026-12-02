package com.goatcompass.profile;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.goatcompass.TestcontainersConfiguration;
import com.goatcompass.identity.application.port.EmailNotificationPort;
import com.goatcompass.importer.application.service.DataImportService;
import com.goatcompass.profile.api.ProfileApi;
import com.goatcompass.shared.application.security.AuthTokenContract;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Cipher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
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

/**
 * API hồ sơ (kỹ năng + nghề mục tiêu) trên Postgres + Redis thật và bộ taxonomy thật.
 * Dữ liệu nạp và ghi trong transaction của test, rollback sau mỗi test.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ProfileIntegrationTest {
    private static final String PASSWORD = "Goat@2026";

    @Autowired
    MockMvc mvc;

    @Autowired
    DataImportService dataImport;

    @Autowired
    ProfileApi profileApi;

    @MockitoBean
    EmailNotificationPort emailNotification;

    private Cookie access;
    private UUID userId;

    @BeforeEach
    void loadDataAndLogin() throws Exception {
        dataImport.importTaxonomy(false);
        loginAsNewUser();
    }

    @Test
    void requiresLogin() throws Exception {
        mvc.perform(get("/api/v1/profile/skills")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/profile/skills/seo").contentType(MediaType.APPLICATION_JSON).content("{\"level\":2}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/profile/targets")).andExpect(status().isUnauthorized());
    }

    @Test
    void assessUpdateAndRemoveSkills() throws Exception {
        mvc.perform(get("/api/v1/profile/skills").cookie(access))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data", hasSize(0)));

        assess("seo", 2).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.skillCode").value("seo"))
                .andExpect(jsonPath("$.data.level").value(2))
                .andExpect(jsonPath("$.data.source").value("SELF"))
                .andExpect(jsonPath("$.data.assessedAt").isNotEmpty());
        assess("seo", 3).andExpect(status().isOk());
        assess("meta-ads", 0).andExpect(status().isOk());

        mvc.perform(get("/api/v1/profile/skills").cookie(access))
                .andExpect(jsonPath("$.data", hasSize(2)))
                .andExpect(jsonPath("$.data[?(@.skillCode=='seo')].level").value(3));

        mvc.perform(delete("/api/v1/profile/skills/seo").cookie(access)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/profile/skills").cookie(access))
                .andExpect(jsonPath("$.data[*].skillCode", containsInAnyOrder("meta-ads")));

        mvc.perform(delete("/api/v1/profile/skills").cookie(access)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/profile/skills").cookie(access)).andExpect(jsonPath("$.data", hasSize(0)));
    }

    @Test
    void rejectsUnknownSkillAndInvalidLevel() throws Exception {
        assess("khong-ton-tai", 2).andExpect(status().isNotFound());
        assess("seo", 5).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Mức kỹ năng phải từ 0 đến 4"));
        assess("seo", -1).andExpect(status().isBadRequest());
    }

    @Test
    void mergeKeepsTheLatestAssessmentAndSkipsUnknownSkills() throws Exception {
        assess("seo", 3).andExpect(status().isOk());

        mvc.perform(post("/api/v1/profile/skills/merge").cookie(access).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"entries":[
                                  {"skillCode":"seo","level":1,"assessedAt":"2020-01-01T00:00:00Z"},
                                  {"skillCode":"meta-ads","level":2,"assessedAt":"2026-12-01T08:00:00Z"},
                                  {"skillCode":"google-analytics","level":1},
                                  {"skillCode":"khong-ton-tai","level":2,"assessedAt":"2026-12-01T08:00:00Z"},
                                  {"skillCode":"content-writing","level":9,"assessedAt":"2026-12-01T08:00:00Z"}
                                ]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.skills", hasSize(3)))
                .andExpect(jsonPath("$.data.skills[?(@.skillCode=='seo')].level").value(3))
                .andExpect(jsonPath("$.data.skills[?(@.skillCode=='meta-ads')].level").value(2))
                .andExpect(jsonPath("$.data.skills[?(@.skillCode=='google-analytics')].level").value(1))
                .andExpect(jsonPath("$.data.skipped", containsInAnyOrder("khong-ton-tai", "content-writing")));

        // Mức trên trình duyệt mới hơn thì thắng
        mvc.perform(post("/api/v1/profile/skills/merge").cookie(access).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"entries":[{"skillCode":"seo","level":4,"assessedAt":"2999-01-01T00:00:00Z"}]}
                                """))
                .andExpect(jsonPath("$.data.skills[?(@.skillCode=='seo')].level").value(4));

        org.assertj.core.api.Assertions.assertThat(profileApi.skillLevels(userId))
                .containsEntry("seo", 4).containsEntry("meta-ads", 2).hasSize(3);
    }

    @Test
    void targetOccupationsAreOrderedVisibleAndAtMostThree() throws Exception {
        mvc.perform(get("/api/v1/profile/targets").cookie(access))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.occupationCodes", hasSize(0)));

        replaceTargets("\"seo-specialist\",\"digital-marketing-specialist\",\"seo-specialist\"")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.occupationCodes[0]").value("seo-specialist"))
                .andExpect(jsonPath("$.data.occupationCodes[1]").value("digital-marketing-specialist"))
                .andExpect(jsonPath("$.data.occupationCodes", hasSize(2)));

        // Đổi thứ tự, thêm, bớt trong một lần
        replaceTargets("\"brand-executive\",\"seo-specialist\"").andExpect(status().isOk());
        mvc.perform(get("/api/v1/profile/targets").cookie(access))
                .andExpect(jsonPath("$.data.occupationCodes[0]").value("brand-executive"))
                .andExpect(jsonPath("$.data.occupationCodes[1]").value("seo-specialist"))
                .andExpect(jsonPath("$.data.occupationCodes", hasSize(2)));

        replaceTargets("\"a\",\"b\",\"c\",\"d\"").andExpect(status().isBadRequest());
        // Nghề thuộc lĩnh vực DRAFT không chọn được
        replaceTargets("\"statutory-auditor\"").andExpect(status().isNotFound());
        replaceTargets("\"khong-ton-tai\"").andExpect(status().isNotFound());

        replaceTargets("").andExpect(status().isOk()).andExpect(jsonPath("$.data.occupationCodes", hasSize(0)));
        org.assertj.core.api.Assertions.assertThat(profileApi.targetOccupations(userId)).isEmpty();
    }

    private ResultActions assess(String code, int level) throws Exception {
        return mvc.perform(put("/api/v1/profile/skills/" + code).cookie(access)
                .contentType(MediaType.APPLICATION_JSON).content("{\"level\":" + level + "}"));
    }

    private ResultActions replaceTargets(String codes) throws Exception {
        return mvc.perform(put("/api/v1/profile/targets").cookie(access).contentType(MediaType.APPLICATION_JSON)
                .content("{\"occupationCodes\":[" + codes + "]}"));
    }

    private void loginAsNewUser() throws Exception {
        String body = mvc.perform(get("/api/v1/auth/public-key"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        byte[] der = Base64.getDecoder().decode(JsonPath.<String>read(body, "$.data.publicKey"));
        PublicKey publicKey = KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
        String password = encrypt(publicKey, PASSWORD);

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String username = "profile_" + suffix;
        String email = "profile." + suffix + "@example.com";
        String registered = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"username":"%s","fullName":"Hồ Sơ","email":"%s","password":"%s","confirmPassword":"%s"}
                        """.formatted(username, email, password, password)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        userId = UUID.fromString(JsonPath.read(registered, "$.data.userId"));

        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(emailNotification, atLeastOnce()).sendVerificationEmail(eq(email), any(), code.capture());
        mvc.perform(post("/api/v1/auth/verify").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"%s","verificationCode":"%s"}
                """.formatted(email, code.getValue()))).andExpect(status().isOk());

        access = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("""
                        {"username":"%s","password":"%s"}
                        """.formatted(username, encrypt(publicKey, PASSWORD))))
                .andExpect(status().isOk()).andReturn().getResponse()
                .getCookie(AuthTokenContract.ACCESS_TOKEN_COOKIE);
    }

    private static String encrypt(PublicKey publicKey, String raw) throws Exception {
        Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        cipher.init(Cipher.ENCRYPT_MODE, publicKey);
        return Base64.getEncoder().encodeToString(cipher.doFinal(raw.getBytes(StandardCharsets.UTF_8)));
    }
}
