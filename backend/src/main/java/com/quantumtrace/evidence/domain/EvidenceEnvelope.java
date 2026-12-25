package com.quantumtrace.evidence.domain;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;

/**
 * Immutable evidence envelope canonicalized using RFC 8785 (JCS), hashed with SHA-256,
 * and stored verbatim as UTF-8 JSON in MinIO.
 * <p>
 * Server-assigned persistence timestamps (createdAt / updatedAt) are stored only in PostgreSQL
 * metadata so idempotent hash checks remain deterministic.
 */
public record EvidenceEnvelope(
        String envelopeVersion,
        String evidenceId,
        String batchId,
        String eventId,
        String organisationId,
        String evidenceType,
        Instant eventTimestamp,
        String canonicalizationSpec,
        String hashAlgorithm,
        SignatureMetadata signature,
        JsonNode payload
) {
    public static final String CURRENT_VERSION = "1.0";
}
