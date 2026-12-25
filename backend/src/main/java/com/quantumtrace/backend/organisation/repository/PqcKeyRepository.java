package com.quantumtrace.backend.organisation.repository;

import com.quantumtrace.backend.organisation.entity.PqcKey;
import com.quantumtrace.backend.organisation.entity.PqcKeyStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PqcKeyRepository extends JpaRepository<PqcKey, Long> {
    Optional<PqcKey> findByKeyId(String keyId);
    boolean existsByKeyId(String keyId);
    List<PqcKey> findByOrganisationIdOrderByKeyVersionDesc(String organisationId);
    Optional<PqcKey> findFirstByOrganisationIdAndStatusOrderByKeyVersionDesc(String organisationId, PqcKeyStatus status);
}

