package com.quantumtrace.transfer.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import com.quantumtrace.organisation.entity.PqcKey;
import com.quantumtrace.organisation.entity.PqcKeyStatus;
import com.quantumtrace.organisation.repository.OrganisationRepository;
import com.quantumtrace.organisation.repository.PqcKeyRepository;
import com.quantumtrace.pqc.client.PqcClient;
import com.quantumtrace.pqc.dto.PqcSignRequest;
import com.quantumtrace.pqc.dto.PqcSignResponse;
import com.quantumtrace.transfer.dto.ConfirmReceiptRequest;
import com.quantumtrace.transfer.dto.TransferBatchRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class TransferService {

    private final BatchRepository batchRepository;
    private final TransferEventRepository transferEventRepository;
    private final OrganisationRepository organisationRepository;
    private final PqcKeyRepository pqcKeyRepository;
    private final PqcClient pqcClient;
    private final EvidenceService evidenceService;
    private final FabricGatewayService fabricGatewayService;
    private final ObjectMapper objectMapper;

    @Transactional
    public TransferEventResponse transferBatch(String batchId, TransferBatchRequest request) {
        if (request.idempotencyKey() != null && !request.idempotencyKey().isBlank()) {
            Optional<TransferEvent> existing = transferEventRepository.findByIdempotencyKey(request.idempotencyKey());
            if (existing.isPresent()) {
                return TransferEventResponse.from(existing.get());
            }
        }

        BatchMetadata batch = batchRepository.findByBatchId(batchId)
                .orElseThrow(() -> new ResourceNotFoundException("Batch not found: " + batchId));

        if (batch.getStatus() == BatchStatus.IN_TRANSIT) {
            throw new ConflictException("Batch is already in transit: " + batchId);
        }
        if (batch.getStatus() == BatchStatus.RECALLED) {
            throw new IllegalArgumentException("Recalled batch cannot be transferred: " + batchId);
        }
        if (!batch.getCurrentOwner().equals(request.fromOrganisation())) {
            throw new IllegalArgumentException("Organisation " + request.fromOrganisation() + " does not own batch " + batchId);
        }
        if (request.fromOrganisation().equals(request.toOrganisation())) {
            throw new IllegalArgumentException("Cannot transfer batch to the same organisation");
        }
        if (!organisationRepository.existsByOrganisationId(request.toOrganisation())) {
            throw new ResourceNotFoundException("Receiver organisation not found: " + request.toOrganisation());
        }
        if (request.quantity() != batch.getQuantity()) {
            throw new IllegalArgumentException("Transfer quantity must match batch quantity: " + batch.getQuantity());
        }

        PqcKey activeKey = getActiveKeyOrThrow(request.fromOrganisation());
        String eventId = "EVT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        Instant now = Instant.now();

        Map<String, Object> payloadFields = Map.of(
                "schemaVersion", 1,
                "eventId", eventId,
                "batchId", batchId,
                "eventType", TransferEventType.HANDOFF.name(),
                "fromOrg", request.fromOrganisation(),
                "toOrg", request.toOrganisation(),
                "quantity", request.quantity(),
                "timestamp", now.toString(),
                "signingAlgorithm", activeKey.getAlgorithm(),
                "keyId", activeKey.getKeyId()
        );
        String canonicalPayload = CanonicalPayloadBuilder.toCanonicalJson(payloadFields);

        PqcSignResponse signature = pqcClient.sign(new PqcSignRequest(
                activeKey.getKeyId(),
                activeKey.getAlgorithm(),
                CanonicalPayloadBuilder.DOMAIN_HANDOFF_V1,
                canonicalPayload
        ));

        JsonNode payloadNode = objectMapper.valueToTree(payloadFields);
        EvidenceStoreResult stored = evidenceService.storeEvidence(new EvidenceUploadRequest(
                batchId,
                eventId,
                request.fromOrganisation(),
                TransferEventType.HANDOFF.name(),
                now,
                normalizeKey(request.idempotencyKey()),
                new SignatureMetadata(
                        activeKey.getAlgorithm(),
                        request.fromOrganisation(),
                        activeKey.getPublicKeyReference(),
                        signature.signatureBase64()
                ),
                payloadNode
        ));

        String evidenceId = stored.response().evidenceId();
        String evidenceHash = stored.response().sha256Hash();

        FabricTransactionResult tx = fabricGatewayService.transferBatch(
                batchId,
                eventId,
                request.fromOrganisation(),
                request.toOrganisation(),
                request.quantity(),
                activeKey.getKeyId(),
                evidenceId,
                evidenceHash
        );

        if (!tx.committed()) {
            log.error("Fabric transferBatch failed after storing evidence; potential orphan evidenceId={} objectKey={} batchId={} eventId={} reason={}",
                    evidenceId, stored.response().objectKey(), batchId, eventId, tx.statusMessage());
            throw new FabricException("Transfer was not committed on Fabric: " + tx.statusMessage());
        }

        batch.setStatus(BatchStatus.IN_TRANSIT);
        batch.setPendingReceiver(request.toOrganisation());
        batchRepository.save(batch);

        TransferEvent event = new TransferEvent();
        event.setEventId(eventId);
        event.setBatchId(batchId);
        event.setFromOrganisation(request.fromOrganisation());
        event.setToOrganisation(request.toOrganisation());
        event.setEventType(TransferEventType.HANDOFF);
        event.setQuantity(request.quantity());
        event.setEventTimestamp(now);
        event.setKeyId(activeKey.getKeyId());
        event.setSigningAlgorithm(activeKey.getAlgorithm());
        event.setEvidenceId(evidenceId);
        event.setEvidenceHash(evidenceHash);
        event.setTransactionId(tx.transactionId());
        event.setTransactionStatus(TransactionStatus.COMMITTED);
        event.setIdempotencyKey(normalizeKey(request.idempotencyKey()));

        return TransferEventResponse.from(transferEventRepository.save(event));
    }

    @Transactional
    public TransferEventResponse confirmReceipt(String batchId, ConfirmReceiptRequest request) {
        if (request.idempotencyKey() != null && !request.idempotencyKey().isBlank()) {
            Optional<TransferEvent> existing = transferEventRepository.findByIdempotencyKey(request.idempotencyKey());
            if (existing.isPresent()) {
                return TransferEventResponse.from(existing.get());
            }
        }

        BatchMetadata batch = batchRepository.findByBatchId(batchId)
                .orElseThrow(() -> new ResourceNotFoundException("Batch not found: " + batchId));

        if (batch.getStatus() != BatchStatus.IN_TRANSIT) {
            throw new IllegalArgumentException("Batch is not in transit: " + batchId);
        }
        if (batch.getPendingReceiver() == null || !batch.getPendingReceiver().equals(request.receiverOrganisation())) {
            throw new IllegalArgumentException("Organisation " + request.receiverOrganisation() + " is not the expected receiver for batch " + batchId);
        }

        PqcKey activeKey = getActiveKeyOrThrow(request.receiverOrganisation());
        String eventId = "EVT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        Instant now = Instant.now();

        Map<String, Object> payloadFields = Map.of(
                "schemaVersion", 1,
                "eventId", eventId,
                "batchId", batchId,
                "eventType", TransferEventType.RECEIPT.name(),
                "fromOrg", batch.getCurrentOwner(),
                "toOrg", request.receiverOrganisation(),
                "quantity", batch.getQuantity(),
                "timestamp", now.toString(),
                "signingAlgorithm", activeKey.getAlgorithm(),
                "keyId", activeKey.getKeyId()
        );
        String canonicalPayload = CanonicalPayloadBuilder.toCanonicalJson(payloadFields);

        PqcSignResponse signature = pqcClient.sign(new PqcSignRequest(
                activeKey.getKeyId(),
                activeKey.getAlgorithm(),
                CanonicalPayloadBuilder.DOMAIN_RECEIPT_V1,
                canonicalPayload
        ));

        JsonNode payloadNode = objectMapper.valueToTree(payloadFields);
        EvidenceStoreResult stored = evidenceService.storeEvidence(new EvidenceUploadRequest(
                batchId,
                eventId,
                request.receiverOrganisation(),
                TransferEventType.RECEIPT.name(),
                now,
                normalizeKey(request.idempotencyKey()),
                new SignatureMetadata(
                        activeKey.getAlgorithm(),
                        request.receiverOrganisation(),
                        activeKey.getPublicKeyReference(),
                        signature.signatureBase64()
                ),
                payloadNode
        ));

        String evidenceId = stored.response().evidenceId();
        String evidenceHash = stored.response().sha256Hash();

        FabricTransactionResult tx = fabricGatewayService.confirmReceipt(
                batchId,
                eventId,
                request.receiverOrganisation(),
                activeKey.getKeyId(),
                evidenceId,
                evidenceHash
        );

        if (!tx.committed()) {
            log.error("Fabric confirmReceipt failed after storing evidence; potential orphan evidenceId={} objectKey={} batchId={} eventId={} reason={}",
                    evidenceId, stored.response().objectKey(), batchId, eventId, tx.statusMessage());
            throw new FabricException("Receipt confirmation was not committed on Fabric: " + tx.statusMessage());
        }

        String previousOwner = batch.getCurrentOwner();
        batch.setCurrentOwner(request.receiverOrganisation());
        batch.setPendingReceiver(null);
        batch.setStatus(BatchStatus.RECEIVED);
        batchRepository.save(batch);

        TransferEvent event = new TransferEvent();
        event.setEventId(eventId);
        event.setBatchId(batchId);
        event.setFromOrganisation(previousOwner);
        event.setToOrganisation(request.receiverOrganisation());
        event.setEventType(TransferEventType.RECEIPT);
        event.setQuantity(batch.getQuantity());
        event.setEventTimestamp(now);
        event.setKeyId(activeKey.getKeyId());
        event.setSigningAlgorithm(activeKey.getAlgorithm());
        event.setEvidenceId(evidenceId);
        event.setEvidenceHash(evidenceHash);
        event.setTransactionId(tx.transactionId());
        event.setTransactionStatus(TransactionStatus.COMMITTED);
        event.setIdempotencyKey(normalizeKey(request.idempotencyKey()));

        return TransferEventResponse.from(transferEventRepository.save(event));
    }

    private PqcKey getActiveKeyOrThrow(String organisationId) {
        return pqcKeyRepository
                .findFirstByOrganisationIdAndStatusOrderByKeyVersionDesc(organisationId, PqcKeyStatus.ACTIVE)
                .orElseThrow(() -> new IllegalArgumentException("No active PQC key registered for organisation: " + organisationId));
    }

    private String normalizeKey(String key) {
        return (key == null || key.isBlank()) ? null : key.trim();
    }
}
