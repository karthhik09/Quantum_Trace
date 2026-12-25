package com.quantumtrace.backend.batch.controller;

import com.quantumtrace.backend.batch.dto.BatchResponse;
import com.quantumtrace.backend.batch.dto.CreateBatchRequest;
import com.quantumtrace.backend.batch.dto.TransferEventResponse;
import com.quantumtrace.backend.batch.service.BatchService;
import com.quantumtrace.backend.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/batches")
@RequiredArgsConstructor
@Tag(name = "Batches", description = "Medicine batch creation, lookup, and supply-chain history")
public class BatchController {

    private final BatchService batchService;

    @PostMapping
    @Operation(summary = "Create a new medicine batch")
    public ResponseEntity<ApiResponse<BatchResponse>> create(@Valid @RequestBody CreateBatchRequest request) {
        BatchResponse created = batchService.createBatch(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Batch created", created));
    }

    @GetMapping
    @Operation(summary = "List all medicine batches")
    public ResponseEntity<ApiResponse<List<BatchResponse>>> list() {
        return ResponseEntity.ok(ApiResponse.ok(batchService.listBatches()));
    }

    @GetMapping("/{batchId}")
    @Operation(summary = "Get medicine batch by ID")
    public ResponseEntity<ApiResponse<BatchResponse>> get(@PathVariable String batchId) {
        return ResponseEntity.ok(ApiResponse.ok(batchService.getBatch(batchId)));
    }

    @GetMapping("/{batchId}/history")
    @Operation(summary = "Get paginated event history for a medicine batch")
    public ResponseEntity<ApiResponse<Page<TransferEventResponse>>> history(
            @PathVariable String batchId,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ResponseEntity.ok(ApiResponse.ok(batchService.getBatchHistory(batchId, pageable)));
    }
}

