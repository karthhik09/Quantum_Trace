package com.quantumtrace.metrics.api;

import com.quantumtrace.common.api.ApiResponse;
import com.quantumtrace.metrics.api.dto.StorageMetricsResponse;
import com.quantumtrace.metrics.service.StorageMetricsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/metrics")
@Tag(name = "Storage Metrics", description = "Evidence storage consumption, Merkle commitment counts, and replica health")
public class StorageMetricsController {

    private final StorageMetricsService metricsService;

    public StorageMetricsController(StorageMetricsService metricsService) {
        this.metricsService = metricsService;
    }

    @GetMapping("/storage")
    @Operation(summary = "Get storage metrics", description = "Calculates total evidence objects, total bytes, status breakdown, Merkle commitment counts, and replica health statistics.")
    public ResponseEntity<ApiResponse<StorageMetricsResponse>> getStorageMetrics() {
        StorageMetricsResponse metrics = metricsService.collectStorageMetrics();
        return ResponseEntity.ok(ApiResponse.ok(metrics));
    }
}
