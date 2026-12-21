package com.bank.genreal.config;

import com.bank.genreal.security.AuthRateLimiter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Registers request interceptors for authentication endpoints. */
@Configuration
@RequiredArgsConstructor
class WebConfig implements WebMvcConfigurer {
    private final AuthRateLimiter limiter;

    /** Applies the authentication request limiter to registration, login, and refresh routes. */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(limiter)
                .addPathPatterns("/api/v1/auth/register", "/api/v1/auth/login", "/api/v1/auth/refresh");
    }
}
