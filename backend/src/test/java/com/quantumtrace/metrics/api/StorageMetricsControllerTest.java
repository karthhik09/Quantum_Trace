package com.quantumtrace.metrics.api;

import com.quantumtrace.common.exception.GlobalExceptionHandler;
import com.quantumtrace.metrics.api.dto.StorageMetricsResponse;
import com.quantumtrace.metrics.service.StorageMetricsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Map;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(StorageMetricsController.class)
@Import(GlobalExceptionHandler.class)
class StorageMetricsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StorageMetricsService metricsService;

    @Test
    void getStorageMetricsReturns200WithAggregatedReport() throws Exception {
        StorageMetricsResponse response = new StorageMetricsResponse(
                3L, 1200L, 400.0,
                Map.of("STORED", 3L),
                new StorageMetricsResponse.MerkleMetrics(1L, 1L, 0L, 0L),
                new StorageMetricsResponse.ReplicaMetrics(3L, 1200L, Map.of("AVAILABLE", 3L)),
                new StorageMetricsResponse.StorageEfficiencyMetrics(0L, 1.0, "test note"),
                Instant.parse("2026-12-25T16:30:00Z")
        );
        when(metricsService.collectStorageMetrics()).thenReturn(response);

        mockMvc.perform(get("/api/metrics/storage"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalEvidenceObjects").value(3))
                .andExpect(jsonPath("$.data.merkleCommitments.totalCommitments").value(1))
                .andExpect(jsonPath("$.data.efficiency.replicationFactor").value(1.0));
    }
}
