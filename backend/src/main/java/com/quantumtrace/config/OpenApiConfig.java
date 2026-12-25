package com.quantumtrace.config;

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
                        .title("QuantumTrace API")
                        .version("0.1.0")
                        .description("Pharmaceutical supply-chain traceability backend with Hyperledger Fabric, PQC, Merkle commitments, and MinIO evidence storage."));
    }
}
