package com.goatcompass.support;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.goatcompass.identity.application.port.EmailNotificationPort;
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
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** Tạo tài khoản mới, xác minh email (OTP lấy từ mock gửi mail) và đăng nhập, cho test cần người dùng. */
public final class TestAccounts {
    private static final String PASSWORD = "Goat@2026";

    private TestAccounts() {
    }

    public record LoggedIn(UUID userId, Cookie access) {
    }

    public static LoggedIn registerAndLogin(MockMvc mvc, EmailNotificationPort emailNotification) throws Exception {
        String body = mvc.perform(get("/api/v1/auth/public-key"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        byte[] der = Base64.getDecoder().decode(JsonPath.<String>read(body, "$.data.publicKey"));
        PublicKey publicKey = KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
        String password = encrypt(publicKey, PASSWORD);

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String username = "user_" + suffix;
        String email = "user." + suffix + "@example.com";
        String registered = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"username":"%s","fullName":"Người Dùng","email":"%s","password":"%s","confirmPassword":"%s"}
                        """.formatted(username, email, password, password)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        UUID userId = UUID.fromString(JsonPath.read(registered, "$.data.userId"));

        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(emailNotification, atLeastOnce()).sendVerificationEmail(eq(email), any(), code.capture());
        mvc.perform(post("/api/v1/auth/verify").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"%s","verificationCode":"%s"}
                """.formatted(email, code.getValue()))).andExpect(status().isOk());

        Cookie access = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("""
                        {"username":"%s","password":"%s"}
                        """.formatted(username, encrypt(publicKey, PASSWORD))))
                .andExpect(status().isOk()).andReturn().getResponse()
                .getCookie(AuthTokenContract.ACCESS_TOKEN_COOKIE);
        return new LoggedIn(userId, access);
    }

    private static String encrypt(PublicKey publicKey, String raw) throws Exception {
        Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        cipher.init(Cipher.ENCRYPT_MODE, publicKey);
        return Base64.getEncoder().encodeToString(cipher.doFinal(raw.getBytes(StandardCharsets.UTF_8)));
    }
}
