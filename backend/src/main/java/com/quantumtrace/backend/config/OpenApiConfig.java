package com.quantumtrace.backend.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI quantumTraceOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("QuantumTrace Backend API")
                        .version("v1")
                        .description("Prototype backend for pharmaceutical supply-chain traceability using ML-DSA-65 (FIPS 204) and Hyperledger Fabric."));
    }
}

