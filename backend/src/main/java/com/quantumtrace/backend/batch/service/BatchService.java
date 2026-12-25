package com.quantumtrace.backend.batch.service;

import com.quantumtrace.backend.batch.dto.BatchResponse;
import com.quantumtrace.backend.batch.dto.CreateBatchRequest;
import com.quantumtrace.backend.batch.dto.TransferEventResponse;
import com.quantumtrace.backend.batch.entity.BatchMetadata;
import com.quantumtrace.backend.batch.entity.BatchStatus;
import com.quantumtrace.backend.batch.entity.TransactionStatus;
import com.quantumtrace.backend.batch.entity.TransferEvent;
import com.quantumtrace.backend.batch.entity.TransferEventType;
import com.quantumtrace.backend.batch.repository.BatchRepository;
import com.quantumtrace.backend.batch.repository.TransferEventRepository;
import com.quantumtrace.backend.blockchain.dto.FabricTransactionResult;
import com.quantumtrace.backend.blockchain.service.FabricGatewayService;
import com.quantumtrace.backend.common.CanonicalPayloadBuilder;
import com.quantumtrace.backend.evidence.dto.EvidenceMetadata;
import com.quantumtrace.backend.evidence.dto.EvidenceStoreRequest;
import com.quantumtrace.backend.evidence.service.EvidenceService;
import com.quantumtrace.backend.exception.BadRequestException;
import com.quantumtrace.backend.exception.ConflictException;
import com.quantumtrace.backend.exception.ResourceNotFoundException;
import com.quantumtrace.backend.organisation.entity.Organisation;
import com.quantumtrace.backend.organisation.entity.OrganisationType;
import com.quantumtrace.backend.organisation.entity.PqcKey;
import com.quantumtrace.backend.organisation.entity.PqcKeyStatus;
import com.quantumtrace.backend.organisation.repository.OrganisationRepository;
import com.quantumtrace.backend.organisation.repository.PqcKeyRepository;
import com.quantumtrace.backend.pqc.client.PqcClient;
import com.quantumtrace.backend.pqc.dto.PqcSignRequest;
import com.quantumtrace.backend.pqc.dto.PqcSignResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BatchService {

    private final BatchRepository batchRepository;
    private final TransferEventRepository transferEventRepository;
    private final OrganisationRepository organisationRepository;
    private final PqcKeyRepository pqcKeyRepository;
    private final PqcClient pqcClient;
    private final EvidenceService evidenceService;
    private final FabricGatewayService fabricGatewayService;

    @Transactional
    public BatchResponse createBatch(CreateBatchRequest request) {
        if (batchRepository.existsByBatchId(request.batchId())) {
            throw new ConflictException("Batch already exists: " + request.batchId());
        }
        if (!request.expiryDate().isAfter(request.manufacturingDate())) {
            throw new BadRequestException("expiryDate must be after manufacturingDate");
        }

        Organisation manufacturer = organisationRepository.findByOrganisationId(request.manufacturerId())
                .orElseThrow(() -> new ResourceNotFoundException("Organisation not found: " + request.manufacturerId()));

        if (manufacturer.getOrganisationType() != OrganisationType.MANUFACTURER) {
            throw new BadRequestException("Only a MANUFACTURER organisation can create a medicine batch");
        }

        PqcKey activeKey = pqcKeyRepository
                .findFirstByOrganisationIdAndStatusOrderByKeyVersionDesc(manufacturer.getOrganisationId(), PqcKeyStatus.ACTIVE)
                .orElseThrow(() -> new BadRequestException("No active PQC key registered for organisation: " + manufacturer.getOrganisationId()));

        String eventId = "EVT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        Instant now = Instant.now();

        String canonicalPayload = CanonicalPayloadBuilder.toCanonicalJson(Map.of(
                "schemaVersion", 1,
                "eventId", eventId,
                "batchId", request.batchId(),
                "eventType", TransferEventType.CREATED.name(),
                "fromOrg", manufacturer.getOrganisationId(),
                "toOrg", manufacturer.getOrganisationId(),
                "quantity", request.quantity(),
                "timestamp", now.toString(),
                "signingAlgorithm", activeKey.getAlgorithm(),
                "keyId", activeKey.getKeyId()
        ));

        PqcSignResponse signature = pqcClient.sign(new PqcSignRequest(
                activeKey.getKeyId(),
                activeKey.getAlgorithm(),
                CanonicalPayloadBuilder.DOMAIN_BATCH_CREATE_V1,
                canonicalPayload
        ));

        EvidenceMetadata evidence = evidenceService.storeSignedEvidence(new EvidenceStoreRequest(
                eventId,
                request.batchId(),
                TransferEventType.CREATED.name(),
                manufacturer.getOrganisationId(),
                activeKey.getKeyId(),
                activeKey.getAlgorithm(),
                canonicalPayload,
                signature.signatureBase64(),
                1
        ));

        FabricTransactionResult tx = fabricGatewayService.createBatch(
                request.batchId(),
                request.medicineName(),
                manufacturer.getOrganisationId(),
                request.quantity(),
                request.manufacturingDate(),
                request.expiryDate(),
                eventId,
                evidence.evidenceId(),
                evidence.contentHashSha256()
        );

        if (!tx.committed()) {
            throw new IllegalStateException("Batch creation was not committed on Fabric: " + tx.statusMessage());
        }

        BatchMetadata batch = new BatchMetadata();
        batch.setBatchId(request.batchId());
        batch.setMedicineName(request.medicineName());
        batch.setManufacturerId(manufacturer.getOrganisationId());
        batch.setQuantity(request.quantity());
        batch.setManufacturingDate(request.manufacturingDate());
        batch.setExpiryDate(request.expiryDate());
        batch.setCurrentOwner(manufacturer.getOrganisationId());
        batch.setStatus(BatchStatus.CREATED);
        BatchMetadata saved = batchRepository.save(batch);

        TransferEvent event = new TransferEvent();
        event.setEventId(eventId);
        event.setBatchId(saved.getBatchId());
        event.setFromOrganisation(manufacturer.getOrganisationId());
        event.setToOrganisation(manufacturer.getOrganisationId());
        event.setEventType(TransferEventType.CREATED);
        event.setQuantity(saved.getQuantity());
        event.setEventTimestamp(now);
        event.setKeyId(activeKey.getKeyId());
        event.setSigningAlgorithm(activeKey.getAlgorithm());
        event.setEvidenceId(evidence.evidenceId());
        event.setEvidenceHash(evidence.contentHashSha256());
        event.setTransactionId(tx.transactionId());
        event.setTransactionStatus(TransactionStatus.COMMITTED);
        transferEventRepository.save(event);

        return BatchResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<BatchResponse> listBatches() {
        return batchRepository.findAll().stream()
                .map(BatchResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public BatchResponse getBatch(String batchId) {
        BatchMetadata batch = batchRepository.findByBatchId(batchId)
                .orElseThrow(() -> new ResourceNotFoundException("Batch not found: " + batchId));
        return BatchResponse.from(batch);
    }

    @Transactional(readOnly = true)
    public Page<TransferEventResponse> getBatchHistory(String batchId, Pageable pageable) {
        if (!batchRepository.existsByBatchId(batchId)) {
            throw new ResourceNotFoundException("Batch not found: " + batchId);
        }
        return transferEventRepository.findByBatchIdOrderByEventTimestampAsc(batchId, pageable)
                .map(TransferEventResponse::from);
    }
}

