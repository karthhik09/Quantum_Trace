package com.quantumtrace.transfer.service;

import com.quantumtrace.batch.dto.BatchResponse;
import com.quantumtrace.batch.dto.CreateBatchRequest;
import com.quantumtrace.batch.dto.TransferEventResponse;
import com.quantumtrace.batch.entity.BatchStatus;
import com.quantumtrace.batch.entity.TransactionStatus;
import com.quantumtrace.batch.entity.TransferEventType;
import com.quantumtrace.batch.service.BatchService;
import com.quantumtrace.evidence.api.dto.EvidenceUploadRequest;
import com.quantumtrace.evidence.api.dto.EvidenceUploadResponse;
import com.quantumtrace.evidence.domain.StorageStatus;
import com.quantumtrace.evidence.service.EvidenceService;
import com.quantumtrace.evidence.service.EvidenceStoreResult;
import com.quantumtrace.organisation.dto.CreateOrganisationRequest;
import com.quantumtrace.organisation.dto.RegisterPqcKeyRequest;
import com.quantumtrace.organisation.entity.OrganisationType;
import com.quantumtrace.organisation.service.OrganisationService;
import com.quantumtrace.transfer.dto.ConfirmReceiptRequest;
import com.quantumtrace.transfer.dto.TransferBatchRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:qt_transfer_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "quantumtrace.minio.auto-create-bucket=false"
})
@Transactional
class BatchAndTransferWorkflowTest {

    @Autowired
    private OrganisationService organisationService;

    @Autowired
    private BatchService batchService;

    @Autowired
    private TransferService transferService;

    @MockitoBean
    private EvidenceService evidenceService;

    @BeforeEach
    void stubEvidenceStorage() {
        when(evidenceService.storeEvidence(any(EvidenceUploadRequest.class))).thenAnswer(inv -> {
            EvidenceUploadRequest req = inv.getArgument(0);
            String evidenceId = "EVD-" + req.eventId();
            EvidenceUploadResponse resp = new EvidenceUploadResponse(
                    evidenceId,
                    req.batchId(),
                    req.eventId(),
                    req.organisationId(),
                    req.evidenceType(),
                    "RFC8785-JCS",
                    "SHA-256",
                    "0".repeat(64),
                    128L,
                    "test-bucket",
                    "evidence/" + evidenceId + ".json",
                    StorageStatus.STORED,
                    false,
                    Instant.now()
            );
            return new EvidenceStoreResult(resp, false);
        });
    }

    @Test
    void executesFullBatchLifecycleWithValidationAndIdempotency() {
        setupOrgWithKey("ORG-MFG-200", OrganisationType.MANUFACTURER, "Org1MSP");
        setupOrgWithKey("ORG-DIST-200", OrganisationType.DISTRIBUTOR, "Org2MSP");

        assertThatThrownBy(() -> batchService.createBatch(new CreateBatchRequest(
                "BATCH-BAD",
                "Paracetamol",
                "ORG-DIST-200",
                500,
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2028, 12, 1)
        ))).isInstanceOf(IllegalArgumentException.class);

        BatchResponse batch = batchService.createBatch(new CreateBatchRequest(
                "BATCH-2001",
                "Paracetamol",
                "ORG-MFG-200",
                1000,
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2028, 12, 1)
        ));
        assertThat(batch.status()).isEqualTo(BatchStatus.CREATED);
        assertThat(batch.currentOwner()).isEqualTo("ORG-MFG-200");

        assertThatThrownBy(() -> transferService.transferBatch("BATCH-2001", new TransferBatchRequest(
                "ORG-DIST-200",
                "ORG-MFG-200",
                1000,
                null
        ))).isInstanceOf(IllegalArgumentException.class);

        TransferEventResponse handoff1 = transferService.transferBatch("BATCH-2001", new TransferBatchRequest(
                "ORG-MFG-200",
                "ORG-DIST-200",
                1000,
                "idem-handoff-2001"
        ));
        TransferEventResponse handoff2 = transferService.transferBatch("BATCH-2001", new TransferBatchRequest(
                "ORG-MFG-200",
                "ORG-DIST-200",
                1000,
                "idem-handoff-2001"
        ));

        assertThat(handoff1.eventType()).isEqualTo(TransferEventType.HANDOFF);
        assertThat(handoff1.transactionStatus()).isEqualTo(TransactionStatus.COMMITTED);
        assertThat(handoff2.eventId()).isEqualTo(handoff1.eventId());

        assertThatThrownBy(() -> transferService.confirmReceipt("BATCH-2001", new ConfirmReceiptRequest(
                "ORG-MFG-200",
                null
        ))).isInstanceOf(IllegalArgumentException.class);

        TransferEventResponse receipt = transferService.confirmReceipt("BATCH-2001", new ConfirmReceiptRequest(
                "ORG-DIST-200",
                "idem-receipt-2001"
        ));
        assertThat(receipt.eventType()).isEqualTo(TransferEventType.RECEIPT);
        assertThat(receipt.transactionStatus()).isEqualTo(TransactionStatus.COMMITTED);

        BatchResponse updated = batchService.getBatch("BATCH-2001");
        assertThat(updated.currentOwner()).isEqualTo("ORG-DIST-200");
        assertThat(updated.status()).isEqualTo(BatchStatus.RECEIVED);
        assertThat(updated.pendingReceiver()).isNull();

        Page<TransferEventResponse> history = batchService.getBatchHistory("BATCH-2001", PageRequest.of(0, 10));
        assertThat(history.getTotalElements()).isEqualTo(3);
        assertThat(history.getContent())
                .extracting(TransferEventResponse::eventType)
                .containsExactly(TransferEventType.CREATED, TransferEventType.HANDOFF, TransferEventType.RECEIPT);
    }

    private void setupOrgWithKey(String orgId, OrganisationType type, String mspId) {
        organisationService.registerOrganisation(new CreateOrganisationRequest(orgId, orgId + " Name", type, mspId));
        organisationService.registerKey(orgId, new RegisterPqcKeyRequest(
                orgId + "-KEY-01",
                "ML-DSA-65",
                "pqc://keys/" + orgId + "-01",
                "sha256:" + orgId,
                1
        ));
    }
}
