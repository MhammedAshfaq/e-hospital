package com.ehospital.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI notificationServiceOpenAPI() {
        return new OpenAPI()
                .servers(List.of(
                        new Server().url("/").description("Gateway / Current Host")
                ))
                .info(new Info()
                        .title("Notification Service API")
                        .description("Multi-channel notification endpoints for E-Hospital platform")
                        .version("1.0.0")
                        .contact(new Contact().name("E-Hospital Team")));
    }
}
