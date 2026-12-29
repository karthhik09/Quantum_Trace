package com.quantumtrace.blockchain.config;

import jakarta.validation.constraints.AssertTrue;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "quantumtrace.fabric")
public class FabricProperties {
    private boolean enabled = false;
    private String mspId = "Org1MSP";
    private String channelName = "quantumtrace";
    private String chaincodeName = "quantumtrace";
    private String peerEndpoint = "localhost:7051";
    private String overrideAuth = "peer0.org1.example.com";
    private String certPath = "";
    private String keyPath = "";
    private String tlsCertPath = "";
    private long evaluateTimeoutSeconds = 5;
    private long endorseTimeoutSeconds = 15;
    private long submitTimeoutSeconds = 15;
    private long commitStatusTimeoutSeconds = 60;

    @AssertTrue(message = "When quantumtrace.fabric.enabled=true, certPath, keyPath, tlsCertPath, and overrideAuth must all be set")
    public boolean isValidWhenEnabled() {
        if (!enabled) {
            return true;
        }
        return notBlank(certPath) && notBlank(keyPath) && notBlank(tlsCertPath) && notBlank(overrideAuth);
    }

    private boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}

