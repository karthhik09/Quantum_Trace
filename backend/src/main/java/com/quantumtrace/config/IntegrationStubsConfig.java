package com.quantumtrace.config;

import com.quantumtrace.blockchain.service.FabricGatewayService;
import com.quantumtrace.blockchain.service.StubFabricGatewayService;
import com.quantumtrace.pqc.client.PqcClient;
import com.quantumtrace.pqc.client.StubPqcClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Registers fallback stub beans only when real PQC / Fabric beans are absent.
@Configuration
@ConditionalOnProperty(name = "quantumtrace.stubs.enabled", havingValue = "true", matchIfMissing = true)
public class IntegrationStubsConfig {

    @Bean
    @ConditionalOnMissingBean(PqcClient.class)
    public PqcClient stubPqcClient() {
        return new StubPqcClient();
    }

    @Bean
    @ConditionalOnMissingBean(FabricGatewayService.class)
    public FabricGatewayService stubFabricGatewayService() {
        return new StubFabricGatewayService();
    }
}

