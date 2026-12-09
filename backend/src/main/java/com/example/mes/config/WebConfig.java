package com.example.mes.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web 配置：开发期允许前端（Vite 默认 5173 端口）跨域访问 /api/**。
 * 方法必须包含 PATCH：派工状态流转与库存调整都是 PATCH。Vite 代理（changeOrigin）会保留浏览器的 Origin 头，
 * 缺少 PATCH 时 Spring 直接返回 403 Invalid CORS request（2026-12-09 QA 发现，ADR-014）。
 * 生产部署建议由 Nginx 同域反向代理，届时把 mes.cors.allowed-origins 置空。
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Value("${mes.cors.allowed-origins:http://localhost:5173,http://127.0.0.1:5173}")
    private String[] allowedOrigins;

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        if (allowedOrigins.length == 0) {
            return;
        }
        registry.addMapping("/api/**")
                .allowedOrigins(allowedOrigins)
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .maxAge(3600);
    }
}
