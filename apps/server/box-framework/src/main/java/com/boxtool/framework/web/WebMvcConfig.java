package com.boxtool.framework.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web 层配置：客户端接口（/app-api）跨域放行，便于 Web 开发服务器与 Tauri 桌面端直接调用。
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    /**
     * 允许的跨域来源，默认放行本机任意端口（Vite 开发端口可能变动，如 5173 / 5174 / 5175）
     * 与 Tauri 两种 origin；生产环境请在配置中改成具体域名。
     */
    @Value("${box.web.cors-allowed-origin-patterns:http://localhost:[*],http://127.0.0.1:[*],tauri://localhost,http://tauri.localhost}")
    private String[] corsAllowedOriginPatterns;

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/app-api/**")
                .allowedOriginPatterns(corsAllowedOriginPatterns)
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .exposedHeaders(HttpHeaders.CONTENT_DISPOSITION)
                .maxAge(3600L);
    }
}
