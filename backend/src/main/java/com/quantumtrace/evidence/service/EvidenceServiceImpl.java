package com.quantumtrace.evidence.service;

import com.quantumtrace.common.exception.ConflictException;
import com.quantumtrace.common.exception.ResourceNotFoundException;
import com.quantumtrace.evidence.api.dto.EvidenceDetailResponse;
import com.quantumtrace.evidence.api.dto.EvidenceUploadRequest;
import com.quantumtrace.evidence.api.dto.EvidenceUploadResponse;
import com.quantumtrace.evidence.domain.EvidenceEnvelope;
import com.quantumtrace.evidence.domain.EvidenceRecord;
import com.quantumtrace.evidence.domain.StorageStatus;
import com.quantumtrace.evidence.exception.EvidenceIntegrityException;
import com.quantumtrace.evidence.repository.EvidenceRecordRepository;
import com.quantumtrace.storage.config.MinioProperties;
import com.quantumtrace.storage.service.ObjectStorageService;
import com.quantumtrace.storage.service.ReplicaService;
import com.quantumtrace.storage.service.StoredObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

@Service
public class EvidenceServiceImpl implements EvidenceService {

    private static final Logger log = LoggerFactory.getLogger(EvidenceServiceImpl.class);
    private static final String CONTENT_TYPE_JSON = "application/json; charset=utf-8";

    private final EvidenceRecordRepository repository;
    private final ObjectStorageService objectStorageService;
    private final CanonicalJsonService canonicalJsonService;
    private final HashingService hashingService;
    private final MinioProperties minioProperties;
    private final ReplicaService replicaService;
    private final Clock clock;

    @Autowired
    public EvidenceServiceImpl(
            EvidenceRecordRepository repository,
            ObjectStorageService objectStorageService,
            CanonicalJsonService canonicalJsonService,
            HashingService hashingService,
            MinioProperties minioProperties,
            ReplicaService replicaService
    ) {
        this(repository, objectStorageService, canonicalJsonService, hashingService, minioProperties, replicaService, Clock.systemUTC());
    }

    EvidenceServiceImpl(
            EvidenceRecordRepository repository,
            ObjectStorageService objectStorageService,
            CanonicalJsonService canonicalJsonService,
            HashingService hashingService,
            MinioProperties minioProperties,
            ReplicaService replicaService,
            Clock clock
    ) {
        this.repository = repository;
        this.objectStorageService = objectStorageService;
        this.canonicalJsonService = canonicalJsonService;
        this.hashingService = hashingService;
        this.minioProperties = minioProperties;
        this.replicaService = replicaService;
        this.clock = clock;
    }

    @Override
    public EvidenceStoreResult storeEvidence(EvidenceUploadRequest request) {
        validatePayloadAndIdentifiers(request);

        String idempotencyKey = resolveIdempotencyKey(request);
        Instant normalizedEventTimestamp = request.eventTimestamp().truncatedTo(ChronoUnit.MICROS);

        Optional<EvidenceRecord> existing = findExisting(idempotencyKey, request.eventId(), request.evidenceType());
        if (existing.isPresent()) {
            return resolveExisting(existing.get(), request, normalizedEventTimestamp);
        }

        String evidenceId = UUID.randomUUID().toString();
        EvidenceEnvelope envelope = buildEnvelope(evidenceId, request, normalizedEventTimestamp);
        byte[] canonicalBytes = canonicalJsonService.canonicalizeToUtf8(envelope);
        String sha256Hash = hashingService.sha256Hex(canonicalBytes);

        String bucket = minioProperties.bucket();
        String objectKey = buildObjectKey(request.organisationId(), request.batchId(), evidenceId);
        StoredObject storedObject = objectStorageService.upload(bucket, objectKey, canonicalBytes, CONTENT_TYPE_JSON);

        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        EvidenceRecord record = new EvidenceRecord(
                evidenceId,
                request.batchId(),
                request.eventId(),
                request.organisationId(),
                request.evidenceType(),
                idempotencyKey,
                normalizedEventTimestamp,
                now,
                now,
                EvidenceEnvelope.CURRENT_VERSION,
                CanonicalJsonService.CANONICALIZATION_SPEC,
                HashingService.ALGORITHM,
                sha256Hash,
                storedObject.sizeBytes(),
                storedObject.bucket(),
                storedObject.objectKey(),
                storedObject.etag(),
                StorageStatus.STORED
        );

        try {
            EvidenceRecord saved = repository.saveAndFlush(record);
            registerPrimaryReplica(saved);
            log.info("Stored evidence '{}' for batch '{}' event '{}' (sha256={})",
                    saved.getEvidenceId(), saved.getBatchId(), saved.getEventId(), saved.getSha256Hash());
            return new EvidenceStoreResult(toUploadResponse(saved, false), false);
        } catch (DataIntegrityViolationException ex) {
            compensateDelete(storedObject.bucket(), storedObject.objectKey(), ex);
            Optional<EvidenceRecord> winner = findExisting(idempotencyKey, request.eventId(), request.evidenceType());
            if (winner.isPresent()) {
                return resolveExisting(winner.get(), request, normalizedEventTimestamp);
            }
            throw new ConflictException("Duplicate evidence record detected for eventId '" + request.eventId() + "'");
        } catch (RuntimeException ex) {
            compensateDelete(storedObject.bucket(), storedObject.objectKey(), ex);
            throw ex;
        }
    }

    @Override
    public EvidenceDetailResponse getEvidence(String evidenceId) {
        if (evidenceId == null || evidenceId.isBlank()) {
            throw new IllegalArgumentException("evidenceId must not be blank");
        }

        EvidenceRecord record = repository.findById(evidenceId)
                .orElseThrow(() -> new ResourceNotFoundException("Evidence record not found: " + evidenceId));

        byte[] storedBytes = objectStorageService.download(record.getObjectBucket(), record.getObjectKey());
        String calculatedHash = hashingService.sha256Hex(storedBytes);

        if (!calculatedHash.equals(record.getSha256Hash())) {
            throw new EvidenceIntegrityException(
                    "Evidence integrity check failed for '" + evidenceId + "': expected SHA-256 "
                            + record.getSha256Hash() + " but computed " + calculatedHash
            );
        }

        EvidenceEnvelope envelope = canonicalJsonService.deserialize(storedBytes, EvidenceEnvelope.class);
        return new EvidenceDetailResponse(
                record.getEvidenceId(),
                record.getBatchId(),
                record.getEventId(),
                record.getOrganisationId(),
                record.getEvidenceType(),
                record.getEventTimestamp(),
                record.getCreatedAt(),
                record.getCanonicalizationSpec(),
                record.getHashAlgorithm(),
                record.getSha256Hash(),
                record.getPayloadSizeBytes(),
                record.getObjectBucket(),
                record.getObjectKey(),
                record.getStorageStatus(),
                true,
                envelope
        );
    }

    private EvidenceStoreResult resolveExisting(
            EvidenceRecord existing,
            EvidenceUploadRequest request,
            Instant normalizedEventTimestamp
    ) {
        EvidenceEnvelope candidateEnvelope = buildEnvelope(existing.getEvidenceId(), request, normalizedEventTimestamp);
        byte[] candidateBytes = canonicalJsonService.canonicalizeToUtf8(candidateEnvelope);
        String candidateHash = hashingService.sha256Hex(candidateBytes);

        if (candidateHash.equals(existing.getSha256Hash())) {
            log.info("Idempotent replay for evidence '{}' (eventId='{}', evidenceType='{}')",
                    existing.getEvidenceId(), existing.getEventId(), existing.getEvidenceType());
            return new EvidenceStoreResult(toUploadResponse(existing, true), true);
        }

        throw new ConflictException(
                "Evidence already exists for eventId '" + existing.getEventId()
                        + "' and evidenceType '" + existing.getEvidenceType()
                        + "' with different content (existingId=" + existing.getEvidenceId() + ")"
        );
    }

    private Optional<EvidenceRecord> findExisting(String idempotencyKey, String eventId, String evidenceType) {
        Optional<EvidenceRecord> byKey = repository.findByIdempotencyKey(idempotencyKey);
        if (byKey.isPresent()) {
            return byKey;
        }
        return repository.findByEventIdAndEvidenceType(eventId, evidenceType);
    }

    private EvidenceEnvelope buildEnvelope(
            String evidenceId,
            EvidenceUploadRequest request,
            Instant normalizedEventTimestamp
    ) {
        return new EvidenceEnvelope(
                EvidenceEnvelope.CURRENT_VERSION,
                evidenceId,
                request.batchId(),
                request.eventId(),
                request.organisationId(),
                request.evidenceType(),
                normalizedEventTimestamp,
                CanonicalJsonService.CANONICALIZATION_SPEC,
                HashingService.ALGORITHM,
                request.signature(),
                request.payload()
        );
    }

    private String resolveIdempotencyKey(EvidenceUploadRequest request) {
        if (request.idempotencyKey() != null && !request.idempotencyKey().isBlank()) {
            return request.idempotencyKey().trim();
        }
        return request.eventId() + ":" + request.evidenceType();
    }

    private String buildObjectKey(String organisationId, String batchId, String evidenceId) {
        return "evidence/" + organisationId + "/" + batchId + "/" + evidenceId + "/envelope.json";
    }

    private void validatePayloadAndIdentifiers(EvidenceUploadRequest request) {
        if (request.payload() == null || request.payload().isNull() || request.payload().isMissingNode()) {
            throw new IllegalArgumentException("Evidence payload must not be null");
        }
        rejectPathTraversal("batchId", request.batchId());
        rejectPathTraversal("eventId", request.eventId());
        rejectPathTraversal("organisationId", request.organisationId());
        rejectPathTraversal("evidenceType", request.evidenceType());
    }

    private void rejectPathTraversal(String fieldName, String value) {
        if (value == null || value.contains("..") || value.contains("/") || value.contains("\\")) {
            throw new IllegalArgumentException(fieldName + " contains invalid path characters");
        }
    }

    private void registerPrimaryReplica(EvidenceRecord saved) {
        try {
            replicaService.registerReplica(
                    saved.getEvidenceId(),
                    ReplicaService.PRIMARY_NODE,
                    saved.getObjectBucket(),
                    saved.getObjectKey(),
                    saved.getSha256Hash(),
                    saved.getPayloadSizeBytes()
            );
        } catch (RuntimeException ex) {
            log.error("Failed to register primary replica metadata for evidence '{}' — metadata reconciliation required",
                    saved.getEvidenceId(), ex);
        }
    }

    private void compensateDelete(String bucket, String objectKey, Exception rootCause) {
        try {
            objectStorageService.delete(bucket, objectKey);
            log.warn("Compensating delete succeeded for orphaned object '{}/{}' after persistence failure: {}",
                    bucket, objectKey, rootCause.getMessage());
        } catch (RuntimeException deleteEx) {
            log.error("ORPHANED OBJECT: compensating delete failed for '{}/{}' after persistence failure",
                    bucket, objectKey, deleteEx);
        }
    }

    private EvidenceUploadResponse toUploadResponse(EvidenceRecord record, boolean idempotentReplay) {
        return new EvidenceUploadResponse(
                record.getEvidenceId(),
                record.getBatchId(),
                record.getEventId(),
                record.getOrganisationId(),
                record.getEvidenceType(),
                record.getCanonicalizationSpec(),
                record.getHashAlgorithm(),
                record.getSha256Hash(),
                record.getPayloadSizeBytes(),
                record.getObjectBucket(),
                record.getObjectKey(),
                record.getStorageStatus(),
                idempotentReplay,
                record.getCreatedAt()
        );
    }
}
