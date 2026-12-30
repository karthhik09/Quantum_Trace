package com.quantumtrace.batch.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.quantumtrace.batch.dto.CreateBatchRequest;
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
import com.quantumtrace.organisation.entity.Organisation;
import com.quantumtrace.organisation.entity.OrganisationStatus;
import com.quantumtrace.organisation.entity.OrganisationType;
import com.quantumtrace.organisation.entity.PqcKey;
import com.quantumtrace.organisation.entity.PqcKeyStatus;
import com.quantumtrace.organisation.repository.OrganisationRepository;
import com.quantumtrace.organisation.repository.PqcKeyRepository;
import com.quantumtrace.pqc.client.PqcClient;
import com.quantumtrace.pqc.dto.PqcSignRequest;
import com.quantumtrace.pqc.dto.PqcSignResponse;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BatchServiceFabricFailureTest {

    @Test
    void throwsFabricExceptionAndDoesNotPersistBatchWhenFabricFails() {
        BatchRepository batchRepo = mock(BatchRepository.class);
        TransferEventRepository eventRepo = mock(TransferEventRepository.class);
        OrganisationRepository orgRepo = mock(OrganisationRepository.class);
        PqcKeyRepository keyRepo = mock(PqcKeyRepository.class);
        PqcClient pqcClient = mock(PqcClient.class);
        EvidenceService evidenceService = mock(EvidenceService.class);
        FabricGatewayService fabricService = mock(FabricGatewayService.class);

        Organisation mfg = new Organisation();
        mfg.setOrganisationId("ORG-MFG-01");
        mfg.setOrganisationType(OrganisationType.MANUFACTURER);
        mfg.setStatus(OrganisationStatus.ACTIVE);

        PqcKey key = new PqcKey();
        key.setKeyId("ORG-MFG-01-KEY-01");
        key.setOrganisationId("ORG-MFG-01");
        key.setAlgorithm("ML-DSA-65");
        key.setPublicKeyReference("pqc://keys/ORG-MFG-01-KEY-01");
        key.setStatus(PqcKeyStatus.ACTIVE);

        when(batchRepo.existsByBatchId("BATCH-FAIL")).thenReturn(false);
        when(orgRepo.findByOrganisationId("ORG-MFG-01")).thenReturn(Optional.of(mfg));
        when(keyRepo.findFirstByOrganisationIdAndStatusOrderByKeyVersionDesc("ORG-MFG-01", PqcKeyStatus.ACTIVE))
                .thenReturn(Optional.of(key));
        when(pqcClient.sign(any(PqcSignRequest.class)))
                .thenReturn(new PqcSignResponse("ORG-MFG-01-KEY-01", "ML-DSA-65", "c2ln", 1));
        when(evidenceService.storeEvidence(any(EvidenceUploadRequest.class)))
                .thenReturn(new EvidenceStoreResult(new EvidenceUploadResponse(
                        "evd-fail-1", "BATCH-FAIL", "EVT-1", "ORG-MFG-01", "CREATED",
                        "RFC8785-JCS", "SHA-256", "0".repeat(64), 100L,
                        "bucket", "evidence/evd-fail-1.json", StorageStatus.STORED, false, Instant.now()
                ), false));
        when(fabricService.createBatch(
                anyString(), anyString(), anyString(), anyInt(),
                any(LocalDate.class), any(LocalDate.class),
                anyString(), anyString(), anyString(), anyString()
        )).thenReturn(new FabricTransactionResult(null, false, "peer unavailable"));

        BatchService service = new BatchService(
                batchRepo, eventRepo, orgRepo, keyRepo, pqcClient, evidenceService, fabricService, new ObjectMapper()
        );

        assertThatThrownBy(() -> service.createBatch(new CreateBatchRequest(
                "BATCH-FAIL", "Paracetamol", "ORG-MFG-01", 100,
                LocalDate.of(2026, 12, 1), LocalDate.of(2028, 12, 1)
        )))
                .isInstanceOf(FabricException.class)
                .hasMessageContaining("peer unavailable");

        verify(batchRepo, never()).save(any());
        verify(eventRepo, never()).save(any());
    }
}

