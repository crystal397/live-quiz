package com.livequiz.config;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * 관리자 토큰. 비밀번호로 서명한 고정 문자열이라 서버를 재시작해도 다시 로그인할 필요가 없고,
 * 비밀번호를 바꾸면 기존 토큰은 모두 무효가 된다.
 */
@Component
public class AdminAuth {

    private final String password;
    private final String token;

    public AdminAuth(AppProperties props) {
        this.password = props.adminPassword();
        this.token = hmac(password, "live-quiz-admin-v1");
    }

    public boolean checkPassword(String candidate) {
        return candidate != null && constantTimeEquals(candidate, password);
    }

    public String token() {
        return token;
    }

    public boolean checkToken(String candidate) {
        return candidate != null && constantTimeEquals(candidate, token);
    }

    private static boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    private static String hmac(String key, String message) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] sig = mac.doFinal(message.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(sig);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
