package com.quantumtrace.backend.pqc.client;

import com.quantumtrace.backend.pqc.dto.PqcSignRequest;
import com.quantumtrace.backend.pqc.dto.PqcSignResponse;
import com.quantumtrace.backend.pqc.dto.PqcVerifyRequest;
import com.quantumtrace.backend.pqc.dto.PqcVerifyResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

// HTTP client calling the isolated Python FastAPI ML-DSA-65 service.
// Enable with quantumtrace.pqc.enabled=true.
@Component("realPqcClient")
@ConditionalOnProperty(name = "quantumtrace.pqc.enabled", havingValue = "true")
public class HttpPqcClient implements PqcClient {

    private final RestClient restClient;

    public HttpPqcClient(
            @Value("${quantumtrace.pqc.base-url:http://localhost:8000}") String baseUrl,
            @Value("${quantumtrace.pqc.connect-timeout-ms:3000}") int connectTimeoutMs,
            @Value("${quantumtrace.pqc.read-timeout-ms:10000}") int readTimeoutMs
    ) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeoutMs);
        factory.setReadTimeout(readTimeoutMs);

        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
    }

    @Override
    public PqcSignResponse sign(PqcSignRequest request) {
        PqcSignResponse response = restClient.post()
                .uri("/api/sign")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(PqcSignResponse.class);

        if (response == null) {
            throw new IllegalStateException("PQC service returned an empty sign response");
        }
        return response;
    }

    @Override
    public PqcVerifyResponse verify(PqcVerifyRequest request) {
        PqcVerifyResponse response = restClient.post()
                .uri("/api/verify")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(PqcVerifyResponse.class);

        if (response == null) {
            throw new IllegalStateException("PQC service returned an empty verify response");
        }
        return response;
    }
}

