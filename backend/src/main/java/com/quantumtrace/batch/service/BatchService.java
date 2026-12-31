package com.quantumtrace.batch.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.quantumtrace.batch.dto.BatchResponse;
import com.quantumtrace.batch.dto.CreateBatchRequest;
import com.quantumtrace.batch.dto.TransferEventResponse;
import com.quantumtrace.batch.entity.BatchMetadata;
import com.quantumtrace.batch.entity.BatchStatus;
import com.quantumtrace.batch.entity.TransactionStatus;
import com.quantumtrace.batch.entity.TransferEvent;
import com.quantumtrace.batch.entity.TransferEventType;
import com.quantumtrace.batch.repository.BatchRepository;
import com.quantumtrace.batch.repository.TransferEventRepository;
import com.quantumtrace.blockchain.dto.FabricTransactionResult;
import com.quantumtrace.blockchain.exception.FabricException;
import com.quantumtrace.blockchain.service.FabricGatewayService;
import com.quantumtrace.common.CanonicalPayloadBuilder;
import com.quantumtrace.common.exception.ConflictException;
import com.quantumtrace.common.exception.ResourceNotFoundException;
import com.quantumtrace.evidence.api.dto.EvidenceUploadRequest;
import com.quantumtrace.evidence.domain.SignatureMetadata;
import com.quantumtrace.evidence.service.EvidenceService;
import com.quantumtrace.evidence.service.EvidenceStoreResult;
import com.quantumtrace.organisation.entity.Organisation;
import com.quantumtrace.organisation.entity.OrganisationType;
import com.quantumtrace.organisation.entity.PqcKey;
import com.quantumtrace.organisation.entity.PqcKeyStatus;
import com.quantumtrace.organisation.repository.OrganisationRepository;
import com.quantumtrace.organisation.repository.PqcKeyRepository;
import com.quantumtrace.pqc.client.PqcClient;
import com.quantumtrace.pqc.dto.PqcSignRequest;
import com.quantumtrace.pqc.dto.PqcSignResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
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
    private final ObjectMapper objectMapper;

    @Transactional
    public BatchResponse createBatch(CreateBatchRequest request) {
        if (batchRepository.existsByBatchId(request.batchId())) {
            throw new ConflictException("Batch already exists: " + request.batchId());
        }
        if (!request.expiryDate().isAfter(request.manufacturingDate())) {
            throw new IllegalArgumentException("expiryDate must be after manufacturingDate");
        }

        Organisation manufacturer = organisationRepository.findByOrganisationId(request.manufacturerId())
                .orElseThrow(() -> new ResourceNotFoundException("Organisation not found: " + request.manufacturerId()));

        if (manufacturer.getOrganisationType() != OrganisationType.MANUFACTURER) {
            throw new IllegalArgumentException("Only a MANUFACTURER organisation can create a medicine batch");
        }

        PqcKey activeKey = pqcKeyRepository
                .findFirstByOrganisationIdAndStatusOrderByKeyVersionDesc(manufacturer.getOrganisationId(), PqcKeyStatus.ACTIVE)
                .orElseThrow(() -> new IllegalArgumentException("No active PQC key registered for organisation: " + manufacturer.getOrganisationId()));

        String eventId = "EVT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        Instant now = Instant.now();

        Map<String, Object> payloadFields = Map.of(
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
        );
        String canonicalPayload = CanonicalPayloadBuilder.toCanonicalJson(payloadFields);

        PqcSignResponse signature = pqcClient.sign(new PqcSignRequest(
                activeKey.getKeyId(),
                activeKey.getAlgorithm(),
                CanonicalPayloadBuilder.DOMAIN_BATCH_CREATE_V1,
                canonicalPayload
        ));

        JsonNode payloadNode = objectMapper.valueToTree(payloadFields);
        EvidenceStoreResult stored = evidenceService.storeEvidence(new EvidenceUploadRequest(
                request.batchId(),
                eventId,
                manufacturer.getOrganisationId(),
                TransferEventType.CREATED.name(),
                now,
                "batch-create-" + eventId,
                new SignatureMetadata(
                        activeKey.getAlgorithm(),
                        manufacturer.getOrganisationId(),
                        activeKey.getPublicKeyReference(),
                        signature.signatureBase64()
                ),
                payloadNode
        ));

        String evidenceId = stored.response().evidenceId();
        String evidenceHash = stored.response().sha256Hash();

        FabricTransactionResult tx = fabricGatewayService.createBatch(
                request.batchId(),
                request.medicineName(),
                manufacturer.getOrganisationId(),
                request.quantity(),
                request.manufacturingDate(),
                request.expiryDate(),
                eventId,
                activeKey.getKeyId(),
                evidenceId,
                evidenceHash
        );

        if (!tx.committed()) {
            log.error("Fabric createBatch failed after storing evidence; potential orphan evidenceId={} objectKey={} batchId={} eventId={} reason={}",
                    evidenceId, stored.response().objectKey(), request.batchId(), eventId, tx.statusMessage());
            throw new FabricException("Batch creation was not committed on Fabric: " + tx.statusMessage());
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
        event.setEvidenceId(evidenceId);
        event.setEvidenceHash(evidenceHash);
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
