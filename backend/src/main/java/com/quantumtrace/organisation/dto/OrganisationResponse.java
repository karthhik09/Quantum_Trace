package com.quantumtrace.organisation.dto;

import com.quantumtrace.organisation.entity.Organisation;
import com.quantumtrace.organisation.entity.OrganisationStatus;
import com.quantumtrace.organisation.entity.OrganisationType;

import java.time.Instant;

public record OrganisationResponse(
        String organisationId,
        String organisationName,
        OrganisationType organisationType,
        String fabricMspId,
        OrganisationStatus status,
        Instant createdAt
) {
    public static OrganisationResponse from(Organisation org) {
        return new OrganisationResponse(
                org.getOrganisationId(),
                org.getOrganisationName(),
                org.getOrganisationType(),
                org.getFabricMspId(),
                org.getStatus(),
                org.getCreatedAt()
        );
    }
}

