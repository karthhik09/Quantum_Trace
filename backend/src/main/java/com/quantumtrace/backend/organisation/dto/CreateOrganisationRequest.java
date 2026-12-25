package com.quantumtrace.backend.organisation.dto;

import com.quantumtrace.backend.organisation.entity.OrganisationType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateOrganisationRequest(
        @NotBlank(message = "organisationId is required")
        @Size(max = 64, message = "organisationId must be at most 64 characters")
        String organisationId,

        @NotBlank(message = "organisationName is required")
        @Size(max = 255, message = "organisationName must be at most 255 characters")
        String organisationName,

        @NotNull(message = "organisationType is required")
        OrganisationType organisationType,

        @NotBlank(message = "fabricMspId is required")
        @Size(max = 128, message = "fabricMspId must be at most 128 characters")
        String fabricMspId
) {
}

