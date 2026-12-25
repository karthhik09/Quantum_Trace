package com.quantumtrace.metrics.service;

import com.quantumtrace.metrics.api.dto.StorageMetricsResponse;

public interface StorageMetricsService {

    StorageMetricsResponse collectStorageMetrics();
}
