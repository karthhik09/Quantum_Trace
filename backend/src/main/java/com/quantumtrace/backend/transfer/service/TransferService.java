package com.quantumtrace.backend.transfer.service;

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
import com.quantumtrace.backend.organisation.entity.PqcKey;
import com.quantumtrace.backend.organisation.entity.PqcKeyStatus;
import com.quantumtrace.backend.organisation.repository.OrganisationRepository;
import com.quantumtrace.backend.organisation.repository.PqcKeyRepository;
import com.quantumtrace.backend.pqc.client.PqcClient;
import com.quantumtrace.backend.pqc.dto.PqcSignRequest;
import com.quantumtrace.backend.pqc.dto.PqcSignResponse;
import com.quantumtrace.backend.transfer.dto.ConfirmReceiptRequest;
import com.quantumtrace.backend.transfer.dto.TransferBatchRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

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
            throw new BadRequestException("Recalled batch cannot be transferred: " + batchId);
        }
        if (!batch.getCurrentOwner().equals(request.fromOrganisation())) {
            throw new BadRequestException("Organisation " + request.fromOrganisation() + " does not own batch " + batchId);
        }
        if (request.fromOrganisation().equals(request.toOrganisation())) {
            throw new BadRequestException("Cannot transfer batch to the same organisation");
        }
        if (!organisationRepository.existsByOrganisationId(request.toOrganisation())) {
            throw new ResourceNotFoundException("Receiver organisation not found: " + request.toOrganisation());
        }
        if (request.quantity() != batch.getQuantity()) {
            throw new BadRequestException("Transfer quantity must match batch quantity: " + batch.getQuantity());
        }

        PqcKey activeKey = getActiveKeyOrThrow(request.fromOrganisation());
        String eventId = "EVT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        Instant now = Instant.now();

        String canonicalPayload = CanonicalPayloadBuilder.toCanonicalJson(Map.of(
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
        ));

        PqcSignResponse signature = pqcClient.sign(new PqcSignRequest(
                activeKey.getKeyId(),
                activeKey.getAlgorithm(),
                CanonicalPayloadBuilder.DOMAIN_HANDOFF_V1,
                canonicalPayload
        ));

        EvidenceMetadata evidence = evidenceService.storeSignedEvidence(new EvidenceStoreRequest(
                eventId,
                batchId,
                TransferEventType.HANDOFF.name(),
                request.fromOrganisation(),
                activeKey.getKeyId(),
                activeKey.getAlgorithm(),
                canonicalPayload,
                signature.signatureBase64(),
                1
        ));

        FabricTransactionResult tx = fabricGatewayService.transferBatch(
                batchId,
                eventId,
                request.fromOrganisation(),
                request.toOrganisation(),
                request.quantity(),
                evidence.evidenceId(),
                evidence.contentHashSha256()
        );

        // Only update batch state and mark committed after Fabric confirms the transaction.
        if (!tx.committed()) {
            throw new IllegalStateException("Transfer was not committed on Fabric: " + tx.statusMessage());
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
        event.setEvidenceId(evidence.evidenceId());
        event.setEvidenceHash(evidence.contentHashSha256());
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
            throw new BadRequestException("Batch is not in transit: " + batchId);
        }
        if (batch.getPendingReceiver() == null || !batch.getPendingReceiver().equals(request.receiverOrganisation())) {
            throw new BadRequestException("Organisation " + request.receiverOrganisation() + " is not the expected receiver for batch " + batchId);
        }

        PqcKey activeKey = getActiveKeyOrThrow(request.receiverOrganisation());
        String eventId = "EVT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        Instant now = Instant.now();

        String canonicalPayload = CanonicalPayloadBuilder.toCanonicalJson(Map.of(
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
        ));

        PqcSignResponse signature = pqcClient.sign(new PqcSignRequest(
                activeKey.getKeyId(),
                activeKey.getAlgorithm(),
                CanonicalPayloadBuilder.DOMAIN_RECEIPT_V1,
                canonicalPayload
        ));

        EvidenceMetadata evidence = evidenceService.storeSignedEvidence(new EvidenceStoreRequest(
                eventId,
                batchId,
                TransferEventType.RECEIPT.name(),
                request.receiverOrganisation(),
                activeKey.getKeyId(),
                activeKey.getAlgorithm(),
                canonicalPayload,
                signature.signatureBase64(),
                1
        ));

        FabricTransactionResult tx = fabricGatewayService.confirmReceipt(
                batchId,
                eventId,
                request.receiverOrganisation(),
                evidence.evidenceId(),
                evidence.contentHashSha256()
        );

        if (!tx.committed()) {
            throw new IllegalStateException("Receipt confirmation was not committed on Fabric: " + tx.statusMessage());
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
        event.setEvidenceId(evidence.evidenceId());
        event.setEvidenceHash(evidence.contentHashSha256());
        event.setTransactionId(tx.transactionId());
        event.setTransactionStatus(TransactionStatus.COMMITTED);
        event.setIdempotencyKey(normalizeKey(request.idempotencyKey()));

        return TransferEventResponse.from(transferEventRepository.save(event));
    }

    private PqcKey getActiveKeyOrThrow(String organisationId) {
        return pqcKeyRepository
                .findFirstByOrganisationIdAndStatusOrderByKeyVersionDesc(organisationId, PqcKeyStatus.ACTIVE)
                .orElseThrow(() -> new BadRequestException("No active PQC key registered for organisation: " + organisationId));
    }

    private String normalizeKey(String key) {
        return (key == null || key.isBlank()) ? null : key.trim();
    }
}

