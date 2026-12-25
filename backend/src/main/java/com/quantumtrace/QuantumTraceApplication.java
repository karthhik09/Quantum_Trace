package com.quantumtrace;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class QuantumTraceApplication {

    public static void main(String[] args) {
        SpringApplication.run(QuantumTraceApplication.class, args);
    }
}
