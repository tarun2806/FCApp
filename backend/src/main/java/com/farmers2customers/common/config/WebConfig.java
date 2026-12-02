package com.farmers2customers.common.config;

import java.nio.file.Paths;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.farmers2customers.auth.security.UserStatusInterceptor;

/** Registers the per-request account-status interceptor for all MVC routes. */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final UserStatusInterceptor userStatusInterceptor;
    private final String uploadDir;

    public WebConfig(UserStatusInterceptor userStatusInterceptor,
                     @Value("${f2c.upload.dir:uploads}") String uploadDir) {
        this.userStatusInterceptor = userStatusInterceptor;
        this.uploadDir = uploadDir;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(userStatusInterceptor).addPathPatterns("/**");
    }

    /**
     * Serves locally stored product images (f2c.storage.backend=local) from the
     * same directory LocalImageStorageService writes to. Spring's resource
     * resolver rejects path traversal, and SecurityConfig already limits
     * anonymous GETs to /uploads/products/**.
     */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String location = Paths.get(uploadDir).toAbsolutePath().normalize().toUri().toString();
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(location.endsWith("/") ? location : location + "/");
    }
}
