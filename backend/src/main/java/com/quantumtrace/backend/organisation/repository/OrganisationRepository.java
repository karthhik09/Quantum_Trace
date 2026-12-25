package com.quantumtrace.backend.organisation.repository;

import com.quantumtrace.backend.organisation.entity.Organisation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface OrganisationRepository extends JpaRepository<Organisation, Long> {
    Optional<Organisation> findByOrganisationId(String organisationId);
    boolean existsByOrganisationId(String organisationId);
}

