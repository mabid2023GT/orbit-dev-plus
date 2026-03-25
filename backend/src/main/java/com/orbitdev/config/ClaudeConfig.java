package com.orbitdev.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
public class ClaudeConfig {

    @Value("${orbitdev.claude.model:claude-sonnet-4-6-20250514}")
    private String model;

    @Bean
    public HttpClient claudeHttpClient() {
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(30))
                .build();
    }

    public String getModel() {
        return model;
    }
}
