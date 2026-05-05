package com.ehospital.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.ehospital.filter.RequestLoggingFilter;
import com.fasterxml.jackson.databind.ObjectMapper;

@Configuration
public class WebConfig {

    @Bean
    public RequestLoggingFilter requestLoggingFilter(ObjectMapper objectMapper) {
        return new RequestLoggingFilter(objectMapper);
    }
}
