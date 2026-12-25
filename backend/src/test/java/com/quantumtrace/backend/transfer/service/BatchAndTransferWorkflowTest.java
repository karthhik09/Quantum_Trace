package com.quantumtrace.backend.transfer.service;

import com.quantumtrace.backend.batch.dto.BatchResponse;
import com.quantumtrace.backend.batch.dto.CreateBatchRequest;
import com.quantumtrace.backend.batch.dto.TransferEventResponse;
import com.quantumtrace.backend.batch.entity.BatchStatus;
import com.quantumtrace.backend.batch.entity.TransactionStatus;
import com.quantumtrace.backend.batch.entity.TransferEventType;
import com.quantumtrace.backend.batch.service.BatchService;
import com.quantumtrace.backend.exception.BadRequestException;
import com.quantumtrace.backend.organisation.dto.CreateOrganisationRequest;
import com.quantumtrace.backend.organisation.dto.RegisterPqcKeyRequest;
import com.quantumtrace.backend.organisation.entity.OrganisationType;
import com.quantumtrace.backend.organisation.service.OrganisationService;
import com.quantumtrace.backend.transfer.dto.ConfirmReceiptRequest;
import com.quantumtrace.backend.transfer.dto.TransferBatchRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class BatchAndTransferWorkflowTest {

    @Autowired
    private OrganisationService organisationService;

    @Autowired
    private BatchService batchService;

    @Autowired
    private TransferService transferService;

    @Test
    void executesFullBatchLifecycleWithValidationAndIdempotency() {
        setupOrgWithKey("ORG-MFG-200", OrganisationType.MANUFACTURER, "Org1MSP");
        setupOrgWithKey("ORG-DIST-200", OrganisationType.DISTRIBUTOR, "Org2MSP");

        // Non-manufacturer cannot create a batch.
        assertThatThrownBy(() -> batchService.createBatch(new CreateBatchRequest(
                "BATCH-BAD",
                "Paracetamol",
                "ORG-DIST-200",
                500,
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2028, 12, 1)
        ))).isInstanceOf(BadRequestException.class);

        // Manufacturer creates a batch.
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

        // Non-owner cannot transfer the batch.
        assertThatThrownBy(() -> transferService.transferBatch("BATCH-2001", new TransferBatchRequest(
                "ORG-DIST-200",
                "ORG-MFG-200",
                1000,
                null
        ))).isInstanceOf(BadRequestException.class);

        // Valid transfer with idempotency key.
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

        // Wrong receiver cannot confirm receipt.
        assertThatThrownBy(() -> transferService.confirmReceipt("BATCH-2001", new ConfirmReceiptRequest(
                "ORG-MFG-200",
                null
        ))).isInstanceOf(BadRequestException.class);

        // Expected receiver confirms receipt.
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

