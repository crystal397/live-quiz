package com.livequiz.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** /api/admin/** 요청은 "Authorization: Bearer <토큰>" 이 있어야 통과한다. */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final AdminAuth auth;

    public WebConfig(AdminAuth auth) {
        this.auth = auth;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) throws Exception {
                if ("OPTIONS".equals(req.getMethod())) {
                    return true;
                }
                String header = req.getHeader("Authorization");
                String token = header != null && header.startsWith("Bearer ") ? header.substring(7) : null;
                if (auth.checkToken(token)) {
                    return true;
                }
                res.setStatus(401);
                res.setContentType("application/json;charset=UTF-8");
                res.getWriter().write("{\"message\":\"관리자 로그인이 필요합니다.\"}");
                return false;
            }
        }).addPathPatterns("/api/admin/**").excludePathPatterns("/api/admin/login");
    }
}
