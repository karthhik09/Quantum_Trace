package com.quantumtrace.verification.port;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class VerificationPortsConfig {

    @Bean
    @ConditionalOnMissingBean(SignatureVerificationPort.class)
    public SignatureVerificationPort defaultSignatureVerificationPort() {
        return new UnavailableSignatureVerificationAdapter();
    }

    @Bean
    @ConditionalOnMissingBean(BlockchainAnchorReader.class)
    public BlockchainAnchorReader defaultBlockchainAnchorReader() {
        return new UnavailableBlockchainAnchorAdapter();
    }
}
