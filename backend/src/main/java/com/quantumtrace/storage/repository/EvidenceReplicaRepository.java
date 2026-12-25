package com.quantumtrace.storage.repository;

import com.quantumtrace.storage.domain.EvidenceReplica;
import com.quantumtrace.storage.domain.ReplicaStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface EvidenceReplicaRepository extends JpaRepository<EvidenceReplica, String> {

    List<EvidenceReplica> findByEvidenceIdOrderByStorageNodeAsc(String evidenceId);

    Optional<EvidenceReplica> findByEvidenceIdAndStorageNode(String evidenceId, String storageNode);

    long countByStatus(ReplicaStatus status);

    @Query("SELECT COALESCE(SUM(r.sizeBytes), 0) FROM EvidenceReplica r")
    long sumSizeBytes();

    @Query("SELECT r.status, COUNT(r) FROM EvidenceReplica r GROUP BY r.status")
    List<Object[]> countGroupedByStatus();
}
