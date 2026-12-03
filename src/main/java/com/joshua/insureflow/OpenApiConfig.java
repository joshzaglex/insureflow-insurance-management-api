package com.joshua.insureflow;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI insureFlowOpenApi() {
        return new OpenAPI().info(new Info()
                .title("InsureFlow Insurance Management API")
                .description("REST API for customers, insurance policies and claims, "
                        + "with enforced business rules and status lifecycles.")
                .version("v1"));
    }
}