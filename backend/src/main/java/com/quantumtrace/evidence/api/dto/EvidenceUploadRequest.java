package com.quantumtrace.evidence.api.dto;

import com.fasterxml.jackson.databind.JsonNode;
import com.quantumtrace.evidence.domain.SignatureMetadata;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record EvidenceUploadRequest(
        @NotBlank(message = "batchId must not be blank")
        @Size(max = 128)
        @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9._-]{0,127}$", message = "batchId contains unsupported characters")
        String batchId,

        @NotBlank(message = "eventId must not be blank")
        @Size(max = 128)
        @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9._-]{0,127}$", message = "eventId contains unsupported characters")
        String eventId,

        @NotBlank(message = "organisationId must not be blank")
        @Size(max = 128)
        @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9._-]{0,127}$", message = "organisationId contains unsupported characters")
        String organisationId,

        @NotBlank(message = "evidenceType must not be blank")
        @Size(max = 64)
        @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$", message = "evidenceType contains unsupported characters")
        String evidenceType,

        @NotNull(message = "eventTimestamp must not be null")
        Instant eventTimestamp,

        @Size(max = 255)
        String idempotencyKey,

        @Valid
        SignatureMetadata signature,

        @NotNull(message = "payload must not be null")
        JsonNode payload
) {
}
