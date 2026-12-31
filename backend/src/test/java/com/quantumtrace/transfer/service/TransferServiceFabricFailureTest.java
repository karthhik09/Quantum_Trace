package com.quantumtrace.transfer.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.quantumtrace.batch.entity.BatchMetadata;
import com.quantumtrace.batch.entity.BatchStatus;
import com.quantumtrace.batch.repository.BatchRepository;
import com.quantumtrace.batch.repository.TransferEventRepository;
import com.quantumtrace.blockchain.dto.FabricTransactionResult;
import com.quantumtrace.blockchain.exception.FabricException;
import com.quantumtrace.blockchain.service.FabricGatewayService;
import com.quantumtrace.evidence.api.dto.EvidenceUploadRequest;
import com.quantumtrace.evidence.api.dto.EvidenceUploadResponse;
import com.quantumtrace.evidence.domain.StorageStatus;
import com.quantumtrace.evidence.service.EvidenceService;
import com.quantumtrace.evidence.service.EvidenceStoreResult;
import com.quantumtrace.organisation.entity.PqcKey;
import com.quantumtrace.organisation.entity.PqcKeyStatus;
import com.quantumtrace.organisation.repository.OrganisationRepository;
import com.quantumtrace.organisation.repository.PqcKeyRepository;
import com.quantumtrace.pqc.client.PqcClient;
import com.quantumtrace.pqc.dto.PqcSignRequest;
import com.quantumtrace.pqc.dto.PqcSignResponse;
import com.quantumtrace.transfer.dto.ConfirmReceiptRequest;
import com.quantumtrace.transfer.dto.TransferBatchRequest;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TransferServiceFabricFailureTest {

    private PqcKey activeKey(String orgId) {
        PqcKey key = new PqcKey();
        key.setKeyId(orgId + "-KEY-01");
        key.setOrganisationId(orgId);
        key.setAlgorithm("ML-DSA-65");
        key.setPublicKeyReference("pqc://keys/" + orgId + "-KEY-01");
        key.setStatus(PqcKeyStatus.ACTIVE);
        return key;
    }

    private EvidenceStoreResult storedEvidence(String batchId, String eventType) {
        return new EvidenceStoreResult(new EvidenceUploadResponse(
                "evd-fail-1", batchId, "EVT-1", "ORG-MFG-01", eventType,
                "RFC8785-JCS", "SHA-256", "0".repeat(64), 100L,
                "bucket", "evidence/evd-fail-1.json", StorageStatus.STORED, false, Instant.now()
        ), false);
    }

    @Test
    void transferBatchThrowsFabricExceptionAndLeavesBatchUnchangedWhenFabricFails() {
        BatchRepository batchRepo = mock(BatchRepository.class);
        TransferEventRepository eventRepo = mock(TransferEventRepository.class);
        OrganisationRepository orgRepo = mock(OrganisationRepository.class);
        PqcKeyRepository keyRepo = mock(PqcKeyRepository.class);
        PqcClient pqcClient = mock(PqcClient.class);
        EvidenceService evidenceService = mock(EvidenceService.class);
        FabricGatewayService fabricService = mock(FabricGatewayService.class);

        BatchMetadata batch = new BatchMetadata();
        batch.setBatchId("BATCH-1");
        batch.setQuantity(100);
        batch.setManufacturingDate(LocalDate.of(2026, 12, 1));
        batch.setExpiryDate(LocalDate.of(2028, 12, 1));
        batch.setCurrentOwner("ORG-MFG-01");
        batch.setStatus(BatchStatus.CREATED);

        when(batchRepo.findByBatchId("BATCH-1")).thenReturn(Optional.of(batch));
        when(orgRepo.existsByOrganisationId("ORG-DIST-01")).thenReturn(true);
        when(keyRepo.findFirstByOrganisationIdAndStatusOrderByKeyVersionDesc("ORG-MFG-01", PqcKeyStatus.ACTIVE))
                .thenReturn(Optional.of(activeKey("ORG-MFG-01")));
        when(pqcClient.sign(any(PqcSignRequest.class)))
                .thenReturn(new PqcSignResponse("ORG-MFG-01-KEY-01", "ML-DSA-65", "c2ln", 1));
        when(evidenceService.storeEvidence(any(EvidenceUploadRequest.class)))
                .thenReturn(storedEvidence("BATCH-1", "HANDOFF"));
        when(fabricService.transferBatch(
                anyString(), anyString(), anyString(), anyString(),
                anyInt(), anyString(), anyString(), anyString()
        )).thenReturn(new FabricTransactionResult(null, false, "peer down"));

        TransferService service = new TransferService(
                batchRepo, eventRepo, orgRepo, keyRepo, pqcClient, evidenceService, fabricService, new ObjectMapper()
        );

        assertThatThrownBy(() -> service.transferBatch("BATCH-1", new TransferBatchRequest(
                "ORG-MFG-01", "ORG-DIST-01", 100, null
        )))
                .isInstanceOf(FabricException.class)
                .hasMessageContaining("peer down");

        assertThat(batch.getStatus()).isEqualTo(BatchStatus.CREATED);
        assertThat(batch.getPendingReceiver()).isNull();
        verify(batchRepo, never()).save(any());
        verify(eventRepo, never()).save(any());
    }

    @Test
    void confirmReceiptThrowsFabricExceptionAndLeavesBatchUnchangedWhenFabricFails() {
        BatchRepository batchRepo = mock(BatchRepository.class);
        TransferEventRepository eventRepo = mock(TransferEventRepository.class);
        OrganisationRepository orgRepo = mock(OrganisationRepository.class);
        PqcKeyRepository keyRepo = mock(PqcKeyRepository.class);
        PqcClient pqcClient = mock(PqcClient.class);
        EvidenceService evidenceService = mock(EvidenceService.class);
        FabricGatewayService fabricService = mock(FabricGatewayService.class);

        BatchMetadata batch = new BatchMetadata();
        batch.setBatchId("BATCH-1");
        batch.setQuantity(100);
        batch.setCurrentOwner("ORG-MFG-01");
        batch.setPendingReceiver("ORG-DIST-01");
        batch.setStatus(BatchStatus.IN_TRANSIT);

        when(batchRepo.findByBatchId("BATCH-1")).thenReturn(Optional.of(batch));
        when(keyRepo.findFirstByOrganisationIdAndStatusOrderByKeyVersionDesc("ORG-DIST-01", PqcKeyStatus.ACTIVE))
                .thenReturn(Optional.of(activeKey("ORG-DIST-01")));
        when(pqcClient.sign(any(PqcSignRequest.class)))
                .thenReturn(new PqcSignResponse("ORG-DIST-01-KEY-01", "ML-DSA-65", "c2ln", 1));
        when(evidenceService.storeEvidence(any(EvidenceUploadRequest.class)))
                .thenReturn(storedEvidence("BATCH-1", "RECEIPT"));
        when(fabricService.confirmReceipt(
                anyString(), anyString(), anyString(),
                anyString(), anyString(), anyString()
        )).thenReturn(new FabricTransactionResult(null, false, "endorsement failed"));

        TransferService service = new TransferService(
                batchRepo, eventRepo, orgRepo, keyRepo, pqcClient, evidenceService, fabricService, new ObjectMapper()
        );

        assertThatThrownBy(() -> service.confirmReceipt("BATCH-1", new ConfirmReceiptRequest(
                "ORG-DIST-01", null
        )))
                .isInstanceOf(FabricException.class)
                .hasMessageContaining("endorsement failed");

        assertThat(batch.getCurrentOwner()).isEqualTo("ORG-MFG-01");
        assertThat(batch.getStatus()).isEqualTo(BatchStatus.IN_TRANSIT);
        verify(batchRepo, never()).save(any());
        verify(eventRepo, never()).save(any());
    }
}

