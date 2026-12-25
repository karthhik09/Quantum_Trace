package com.quantumtrace.backend.organisation.service;

import com.quantumtrace.backend.exception.ConflictException;
import com.quantumtrace.backend.organisation.dto.CreateOrganisationRequest;
import com.quantumtrace.backend.organisation.dto.OrganisationResponse;
import com.quantumtrace.backend.organisation.dto.PqcKeyResponse;
import com.quantumtrace.backend.organisation.dto.RegisterPqcKeyRequest;
import com.quantumtrace.backend.organisation.entity.OrganisationType;
import com.quantumtrace.backend.organisation.entity.PqcKeyStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class OrganisationServiceTest {

    @Autowired
    private OrganisationService organisationService;

    @Test
    void registersOrganisationAndRejectsDuplicate() {
        CreateOrganisationRequest request = new CreateOrganisationRequest(
                "ORG-MFG-100",
                "Test Pharma",
                OrganisationType.MANUFACTURER,
                "Org1MSP"
        );

        OrganisationResponse created = organisationService.registerOrganisation(request);
        assertThat(created.organisationId()).isEqualTo("ORG-MFG-100");
        assertThat(created.organisationType()).isEqualTo(OrganisationType.MANUFACTURER);

        assertThatThrownBy(() -> organisationService.registerOrganisation(request))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void rotatesPreviousKeyAndSupportsRevocation() {
        organisationService.registerOrganisation(new CreateOrganisationRequest(
                "ORG-DIST-100",
                "Test Distributor",
                OrganisationType.DISTRIBUTOR,
                "Org2MSP"
        ));

        organisationService.registerKey("ORG-DIST-100", new RegisterPqcKeyRequest(
                "ORG-DIST-100-KEY-1",
                "ML-DSA-65",
                "pqc://keys/1",
                "hash1",
                1
        ));

        PqcKeyResponse secondKey = organisationService.registerKey("ORG-DIST-100", new RegisterPqcKeyRequest(
                "ORG-DIST-100-KEY-2",
                "ML-DSA-65",
                "pqc://keys/2",
                "hash2",
                2
        ));

        assertThat(secondKey.status()).isEqualTo(PqcKeyStatus.ACTIVE);

        List<PqcKeyResponse> keys = organisationService.listKeys("ORG-DIST-100");
        assertThat(keys).hasSize(2);
        assertThat(keys.get(0).keyId()).isEqualTo("ORG-DIST-100-KEY-2");
        assertThat(keys.get(0).status()).isEqualTo(PqcKeyStatus.ACTIVE);
        assertThat(keys.get(1).keyId()).isEqualTo("ORG-DIST-100-KEY-1");
        assertThat(keys.get(1).status()).isEqualTo(PqcKeyStatus.ROTATED);

        PqcKeyResponse revoked = organisationService.revokeKey("ORG-DIST-100", "ORG-DIST-100-KEY-2");
        assertThat(revoked.status()).isEqualTo(PqcKeyStatus.REVOKED);
        assertThat(revoked.revokedAt()).isNotNull();
    }
}

