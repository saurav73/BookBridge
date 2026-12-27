package com.bookbridge.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Spring MVC configuration: CORS mappings and static resource handlers.
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {
    
    @Value("${file.upload-dir:uploads}")
    private String uploadDir;
    
    /** Allows the local frontend origins (localhost:3000/8080) with credentials, for all methods. */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOrigins("http://localhost:3000", "http://localhost:8080") // Corrected origin
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .allowCredentials(true)
                .maxAge(3600);
    }
    
    /** Serves uploaded book photos from the configured upload directory under /uploads/**. */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // A blank file.upload-dir made this "file:/", serving the whole
        // filesystem under /uploads/**. Fall back to the default upload
        // directory (FileStorageService rejects a blank value outright,
        // so this only guards the resource handler itself), and trim to
        // match the directory uploads are actually stored in.
        String normalizedUploadDir = uploadDir == null || uploadDir.trim().isEmpty()
                ? "uploads"
                : uploadDir.trim();
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations("file:" + normalizedUploadDir + "/");
    }
}