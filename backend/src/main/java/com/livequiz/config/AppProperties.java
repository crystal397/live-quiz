package com.livequiz.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** application.properties 의 app.* 값. */
@ConfigurationProperties("app")
public record AppProperties(String adminPassword, String uploadDir, long readyMs) {

    public AppProperties {
        if (adminPassword == null || adminPassword.isBlank()) {
            throw new IllegalStateException(
                    "ADMIN_PASSWORD 환경변수가 비어 있습니다. .env 파일에 관리자 비밀번호를 지정하세요.");
        }
    }
}
