package com.call91.global.config;

import com.call91.global.web.ActorHeaderResolver;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final ActorHeaderResolver actorHeaderResolver;

    public WebMvcConfig(ActorHeaderResolver actorHeaderResolver) {
        this.actorHeaderResolver = actorHeaderResolver;
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(actorHeaderResolver);
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        // 시연용: 모든 origin 허용
        registry.addMapping("/**")
                .allowedOriginPatterns("*")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .allowCredentials(true);
    }
}
