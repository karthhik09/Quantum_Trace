package com.quantumtrace.evidence.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.quantumtrace.common.exception.ConflictException;
import com.quantumtrace.common.exception.ResourceNotFoundException;
import com.quantumtrace.evidence.api.dto.EvidenceDetailResponse;
import com.quantumtrace.evidence.api.dto.EvidenceUploadRequest;
import com.quantumtrace.evidence.domain.EvidenceEnvelope;
import com.quantumtrace.evidence.domain.EvidenceRecord;
import com.quantumtrace.evidence.domain.SignatureMetadata;
import com.quantumtrace.evidence.domain.StorageStatus;
import com.quantumtrace.evidence.exception.EvidenceIntegrityException;
import com.quantumtrace.evidence.repository.EvidenceRecordRepository;
import com.quantumtrace.storage.config.MinioProperties;
import com.quantumtrace.storage.service.ObjectStorageService;
import com.quantumtrace.storage.service.ReplicaService;
import com.quantumtrace.storage.service.StoredObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EvidenceServiceImplTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-24T17:00:00Z");
    private static final String BUCKET = "quantumtrace-evidence";

    private EvidenceRecordRepository repository;
    private ObjectStorageService storageService;
    private ReplicaService replicaService;
    private CanonicalJsonService canonicalJsonService;
    private HashingService hashingService;
    private EvidenceServiceImpl evidenceService;
    private ObjectMapper mapper;

    @BeforeEach
    void setUp() {
        repository = mock(EvidenceRecordRepository.class);
        storageService = mock(ObjectStorageService.class);
        replicaService = mock(ReplicaService.class);
        canonicalJsonService = new CanonicalJsonService();
        hashingService = new HashingService();
        mapper = new ObjectMapper();
        MinioProperties minioProperties = new MinioProperties(
                "http://localhost:9000", "key", "secret", BUCKET, false, false
        );
        evidenceService = new EvidenceServiceImpl(
                repository,
                storageService,
                canonicalJsonService,
                hashingService,
                minioProperties,
                replicaService,
                Clock.fixed(FIXED_NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void storeEvidenceCanonicalizesHashesUploadsAndPersistsMetadata() throws Exception {
        EvidenceUploadRequest request = sampleRequest("{\"tempC\":4.0,\"sensor\":\"S1\"}", null);
        when(repository.findByIdempotencyKey(anyString())).thenReturn(Optional.empty());
        when(repository.findByEventIdAndEvidenceType(anyString(), anyString())).thenReturn(Optional.empty());
        when(storageService.upload(eq(BUCKET), anyString(), any(byte[].class), anyString()))
                .thenAnswer(inv -> {
                    byte[] bytes = inv.getArgument(2);
                    return new StoredObject(BUCKET, inv.getArgument(1), bytes.length, "etag-1", inv.getArgument(3));
                });
        when(repository.saveAndFlush(any(EvidenceRecord.class))).thenAnswer(inv -> inv.getArgument(0));

        EvidenceStoreResult result = evidenceService.storeEvidence(request);

        assertThat(result.duplicate()).isFalse();
        assertThat(result.response().storageStatus()).isEqualTo(StorageStatus.STORED);
        assertThat(result.response().canonicalizationSpec()).isEqualTo("RFC8785-JCS");
        assertThat(result.response().hashAlgorithm()).isEqualTo("SHA-256");
        assertThat(result.response().sha256Hash()).matches("^[0-9a-f]{64}$");
        assertThat(result.response().objectKey()).startsWith("evidence/org-mfg/batch-001/").endsWith("/envelope.json");

        ArgumentCaptor<byte[]> bytesCaptor = ArgumentCaptor.forClass(byte[].class);
        verify(storageService).upload(eq(BUCKET), anyString(), bytesCaptor.capture(), anyString());
        assertThat(hashingService.sha256Hex(bytesCaptor.getValue())).isEqualTo(result.response().sha256Hash());
        verify(replicaService).registerReplica(
                eq(result.response().evidenceId()),
                eq(ReplicaService.PRIMARY_NODE),
                eq(BUCKET),
                eq(result.response().objectKey()),
                eq(result.response().sha256Hash()),
                eq(result.response().payloadSizeBytes())
        );
    }

    @Test
    void storeEvidenceReturnsIdempotentReplayWhenLogicalContentMatches() throws Exception {
        EvidenceUploadRequest request1 = sampleRequest("{\"b\":2,\"a\":1}", null);
        EvidenceUploadRequest request2 = sampleRequest("{ \"a\" : 1 , \"b\" : 2.0 }", null);

        String existingId = "ev-existing-1";
        EvidenceEnvelope existingEnvelope = new EvidenceEnvelope(
                EvidenceEnvelope.CURRENT_VERSION,
                existingId,
                request1.batchId(),
                request1.eventId(),
                request1.organisationId(),
                request1.evidenceType(),
                request1.eventTimestamp(),
                CanonicalJsonService.CANONICALIZATION_SPEC,
                HashingService.ALGORITHM,
                request1.signature(),
                request1.payload()
        );
        byte[] existingBytes = canonicalJsonService.canonicalizeToUtf8(existingEnvelope);
        String existingHash = hashingService.sha256Hex(existingBytes);
        EvidenceRecord existingRecord = recordWith(existingId, existingHash, existingBytes.length);

        when(repository.findByIdempotencyKey("evt-001:BATCH_TRANSFER")).thenReturn(Optional.of(existingRecord));

        EvidenceStoreResult result = evidenceService.storeEvidence(request2);

        assertThat(result.duplicate()).isTrue();
        assertThat(result.response().idempotentReplay()).isTrue();
        assertThat(result.response().evidenceId()).isEqualTo(existingId);
        verify(storageService, never()).upload(anyString(), anyString(), any(), anyString());
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void storeEvidenceThrowsConflictWhenDuplicateHasDifferentPayload() throws Exception {
        EvidenceUploadRequest original = sampleRequest("{\"tempC\":4}", null);
        EvidenceUploadRequest tampered = sampleRequest("{\"tempC\":99}", null);

        String existingId = "ev-existing-2";
        EvidenceEnvelope envelope = new EvidenceEnvelope(
                EvidenceEnvelope.CURRENT_VERSION,
                existingId,
                original.batchId(),
                original.eventId(),
                original.organisationId(),
                original.evidenceType(),
                original.eventTimestamp(),
                CanonicalJsonService.CANONICALIZATION_SPEC,
                HashingService.ALGORITHM,
                original.signature(),
                original.payload()
        );
        byte[] bytes = canonicalJsonService.canonicalizeToUtf8(envelope);
        EvidenceRecord existingRecord = recordWith(existingId, hashingService.sha256Hex(bytes), bytes.length);

        when(repository.findByIdempotencyKey("evt-001:BATCH_TRANSFER")).thenReturn(Optional.of(existingRecord));

        assertThatThrownBy(() -> evidenceService.storeEvidence(tampered))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("different content");
        verify(storageService, never()).upload(anyString(), anyString(), any(), anyString());
    }

    @Test
    void storeEvidenceDeletesOrphanedMinioObjectOnDatabaseFailure() throws Exception {
        EvidenceUploadRequest request = sampleRequest("{\"tempC\":4}", null);
        when(repository.findByIdempotencyKey(anyString())).thenReturn(Optional.empty());
        when(repository.findByEventIdAndEvidenceType(anyString(), anyString())).thenReturn(Optional.empty());
        when(storageService.upload(eq(BUCKET), anyString(), any(byte[].class), anyString()))
                .thenAnswer(inv -> new StoredObject(BUCKET, inv.getArgument(1), 100L, "etag", "application/json"));
        when(repository.saveAndFlush(any(EvidenceRecord.class))).thenThrow(new IllegalStateException("db down"));

        assertThatThrownBy(() -> evidenceService.storeEvidence(request))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("db down");

        verify(storageService).delete(eq(BUCKET), anyString());
    }

    @Test
    void storeEvidenceRecoversIdempotentReplayAfterConcurrentIntegrityViolation() throws Exception {
        EvidenceUploadRequest request = sampleRequest("{\"tempC\":4}", null);
        String winnerId = "ev-winner-1";
        EvidenceEnvelope winnerEnvelope = new EvidenceEnvelope(
                EvidenceEnvelope.CURRENT_VERSION,
                winnerId,
                request.batchId(),
                request.eventId(),
                request.organisationId(),
                request.evidenceType(),
                request.eventTimestamp(),
                CanonicalJsonService.CANONICALIZATION_SPEC,
                HashingService.ALGORITHM,
                request.signature(),
                request.payload()
        );
        byte[] winnerBytes = canonicalJsonService.canonicalizeToUtf8(winnerEnvelope);
        EvidenceRecord winnerRecord = recordWith(winnerId, hashingService.sha256Hex(winnerBytes), winnerBytes.length);

        when(repository.findByIdempotencyKey("evt-001:BATCH_TRANSFER"))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(winnerRecord));
        when(repository.findByEventIdAndEvidenceType(anyString(), anyString())).thenReturn(Optional.empty());
        when(storageService.upload(eq(BUCKET), anyString(), any(byte[].class), anyString()))
                .thenAnswer(inv -> new StoredObject(BUCKET, inv.getArgument(1), 100L, "etag", "application/json"));
        when(repository.saveAndFlush(any(EvidenceRecord.class)))
                .thenThrow(new DataIntegrityViolationException("unique constraint violation"));

        EvidenceStoreResult result = evidenceService.storeEvidence(request);

        assertThat(result.duplicate()).isTrue();
        assertThat(result.response().evidenceId()).isEqualTo(winnerId);
        verify(storageService).delete(eq(BUCKET), anyString());
    }

    @Test
    void getEvidenceVerifiesIntegrityAndReturnsEnvelope() throws Exception {
        EvidenceUploadRequest request = sampleRequest("{\"tempC\":4}", null);
        EvidenceEnvelope envelope = new EvidenceEnvelope(
                EvidenceEnvelope.CURRENT_VERSION,
                "ev-123",
                request.batchId(),
                request.eventId(),
                request.organisationId(),
                request.evidenceType(),
                request.eventTimestamp(),
                CanonicalJsonService.CANONICALIZATION_SPEC,
                HashingService.ALGORITHM,
                request.signature(),
                request.payload()
        );
        byte[] bytes = canonicalJsonService.canonicalizeToUtf8(envelope);
        String hash = hashingService.sha256Hex(bytes);
        EvidenceRecord record = recordWith("ev-123", hash, bytes.length);

        when(repository.findById("ev-123")).thenReturn(Optional.of(record));
        when(storageService.download(BUCKET, record.getObjectKey())).thenReturn(bytes);

        EvidenceDetailResponse detail = evidenceService.getEvidence("ev-123");

        assertThat(detail.integrityCheckPassed()).isTrue();
        assertThat(detail.sha256Hash()).isEqualTo(hash);
        assertThat(detail.envelope()).isEqualTo(envelope);
    }

    @Test
    void getEvidenceDetectsTamperedBytesAndThrowsIntegrityException() {
        EvidenceRecord record = recordWith("ev-tampered", "a".repeat(64), 42);
        when(repository.findById("ev-tampered")).thenReturn(Optional.of(record));
        when(storageService.download(BUCKET, record.getObjectKey()))
                .thenReturn("{\"tampered\":true}".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> evidenceService.getEvidence("ev-tampered"))
                .isInstanceOf(EvidenceIntegrityException.class)
                .hasMessageContaining("integrity check failed");
    }

    @Test
    void getEvidenceThrowsNotFoundWhenMetadataMissing() {
        when(repository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> evidenceService.getEvidence("missing"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void storeEvidenceRejectsPathTraversalIdentifiers() throws Exception {
        EvidenceUploadRequest request = new EvidenceUploadRequest(
                "../escape",
                "evt-001",
                "org-mfg",
                "BATCH_TRANSFER",
                Instant.parse("2026-12-24T16:30:00Z"),
                null,
                null,
                mapper.readTree("{\"ok\":true}")
        );

        assertThatThrownBy(() -> evidenceService.storeEvidence(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("invalid path characters");
    }

    private EvidenceUploadRequest sampleRequest(String payloadJson, String idempotencyKey) throws Exception {
        return new EvidenceUploadRequest(
                "batch-001",
                "evt-001",
                "org-mfg",
                "BATCH_TRANSFER",
                Instant.parse("2026-12-24T16:30:00Z"),
                idempotencyKey,
                new SignatureMetadata("ML-DSA-65", "org-mfg", "keys/org-mfg/1", "c2lnbmF0dXJl"),
                mapper.readTree(payloadJson)
        );
    }

    private EvidenceRecord recordWith(String evidenceId, String hash, long sizeBytes) {
        return new EvidenceRecord(
                evidenceId,
                "batch-001",
                "evt-001",
                "org-mfg",
                "BATCH_TRANSFER",
                "evt-001:BATCH_TRANSFER",
                Instant.parse("2026-12-24T16:30:00Z"),
                FIXED_NOW,
                FIXED_NOW,
                EvidenceEnvelope.CURRENT_VERSION,
                CanonicalJsonService.CANONICALIZATION_SPEC,
                HashingService.ALGORITHM,
                hash,
                sizeBytes,
                BUCKET,
                "evidence/org-mfg/batch-001/" + evidenceId + "/envelope.json",
                "etag-1",
                StorageStatus.STORED
        );
    }
}
