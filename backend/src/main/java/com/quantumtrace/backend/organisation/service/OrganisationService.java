package com.quantumtrace.backend.organisation.service;

import com.quantumtrace.backend.exception.ConflictException;
import com.quantumtrace.backend.exception.ResourceNotFoundException;
import com.quantumtrace.backend.organisation.dto.CreateOrganisationRequest;
import com.quantumtrace.backend.organisation.dto.OrganisationResponse;
import com.quantumtrace.backend.organisation.dto.PqcKeyResponse;
import com.quantumtrace.backend.organisation.dto.RegisterPqcKeyRequest;
import com.quantumtrace.backend.organisation.entity.Organisation;
import com.quantumtrace.backend.organisation.entity.OrganisationStatus;
import com.quantumtrace.backend.organisation.entity.PqcKey;
import com.quantumtrace.backend.organisation.entity.PqcKeyStatus;
import com.quantumtrace.backend.organisation.repository.OrganisationRepository;
import com.quantumtrace.backend.organisation.repository.PqcKeyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class OrganisationService {

    private final OrganisationRepository organisationRepository;
    private final PqcKeyRepository pqcKeyRepository;

    @Transactional
    public OrganisationResponse registerOrganisation(CreateOrganisationRequest request) {
        if (organisationRepository.existsByOrganisationId(request.organisationId())) {
            throw new ConflictException("Organisation already exists: " + request.organisationId());
        }

        Organisation org = new Organisation();
        org.setOrganisationId(request.organisationId());
        org.setOrganisationName(request.organisationName());
        org.setOrganisationType(request.organisationType());
        org.setFabricMspId(request.fabricMspId());
        org.setStatus(OrganisationStatus.ACTIVE);

        return OrganisationResponse.from(organisationRepository.save(org));
    }

    @Transactional(readOnly = true)
    public List<OrganisationResponse> listOrganisations() {
        return organisationRepository.findAll().stream()
                .map(OrganisationResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public OrganisationResponse getOrganisation(String organisationId) {
        Organisation org = findOrganisationOrThrow(organisationId);
        return OrganisationResponse.from(org);
    }

    @Transactional
    public PqcKeyResponse registerKey(String organisationId, RegisterPqcKeyRequest request) {
        findOrganisationOrThrow(organisationId);

        if (pqcKeyRepository.existsByKeyId(request.keyId())) {
            throw new ConflictException("PQC key already exists: " + request.keyId());
        }

        // Mark previously active key as rotated so historical verification remains possible.
        pqcKeyRepository.findFirstByOrganisationIdAndStatusOrderByKeyVersionDesc(organisationId, PqcKeyStatus.ACTIVE)
                .ifPresent(existing -> {
                    existing.setStatus(PqcKeyStatus.ROTATED);
                    pqcKeyRepository.save(existing);
                });

        PqcKey key = new PqcKey();
        key.setKeyId(request.keyId());
        key.setOrganisationId(organisationId);
        key.setAlgorithm(request.algorithm());
        key.setPublicKeyReference(request.publicKeyReference());
        key.setPublicKeyHash(request.publicKeyHash());
        key.setKeyVersion(request.keyVersion());
        key.setStatus(PqcKeyStatus.ACTIVE);

        return PqcKeyResponse.from(pqcKeyRepository.save(key));
    }

    @Transactional(readOnly = true)
    public List<PqcKeyResponse> listKeys(String organisationId) {
        findOrganisationOrThrow(organisationId);
        return pqcKeyRepository.findByOrganisationIdOrderByKeyVersionDesc(organisationId).stream()
                .map(PqcKeyResponse::from)
                .toList();
    }

    @Transactional
    public PqcKeyResponse revokeKey(String organisationId, String keyId) {
        findOrganisationOrThrow(organisationId);

        PqcKey key = pqcKeyRepository.findByKeyId(keyId)
                .filter(k -> k.getOrganisationId().equals(organisationId))
                .orElseThrow(() -> new ResourceNotFoundException("PQC key not found: " + keyId));

        if (key.getStatus() == PqcKeyStatus.REVOKED) {
            return PqcKeyResponse.from(key);
        }

        key.setStatus(PqcKeyStatus.REVOKED);
        key.setRevokedAt(Instant.now());
        return PqcKeyResponse.from(pqcKeyRepository.save(key));
    }

    private Organisation findOrganisationOrThrow(String organisationId) {
        return organisationRepository.findByOrganisationId(organisationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organisation not found: " + organisationId));
    }
}

