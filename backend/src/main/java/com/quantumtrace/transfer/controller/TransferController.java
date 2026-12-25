package com.quantumtrace.transfer.controller;

import com.quantumtrace.batch.dto.TransferEventResponse;
import com.quantumtrace.common.api.ApiResponse;
import com.quantumtrace.transfer.dto.ConfirmReceiptRequest;
import com.quantumtrace.transfer.dto.TransferBatchRequest;
import com.quantumtrace.transfer.service.TransferService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/batches/{batchId}")
@RequiredArgsConstructor
@Tag(name = "Transfers", description = "Ownership handoff and receipt confirmation")
public class TransferController {

    private final TransferService transferService;

    @PostMapping("/transfer")
    @Operation(summary = "Initiate ownership transfer for a medicine batch")
    public ResponseEntity<ApiResponse<TransferEventResponse>> transfer(
            @PathVariable String batchId,
            @Valid @RequestBody TransferBatchRequest request
    ) {
        TransferEventResponse event = transferService.transferBatch(batchId, request);
        return ResponseEntity.ok(ApiResponse.ok("Transfer committed", event));
    }

    @PostMapping("/receive")
    @Operation(summary = "Confirm receipt of an in-transit medicine batch")
    public ResponseEntity<ApiResponse<TransferEventResponse>> receive(
            @PathVariable String batchId,
            @Valid @RequestBody ConfirmReceiptRequest request
    ) {
        TransferEventResponse event = transferService.confirmReceipt(batchId, request);
        return ResponseEntity.ok(ApiResponse.ok("Receipt confirmed", event));
    }
}

