package com.quantumtrace.merkle.repository;

import com.quantumtrace.merkle.domain.MerkleCommitment;
import com.quantumtrace.merkle.domain.MerkleCommitmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MerkleCommitmentRepository extends JpaRepository<MerkleCommitment, String> {

    Optional<MerkleCommitment> findByMerkleRoot(String merkleRoot);

    List<MerkleCommitment> findByStatusOrderByCommittedAtAsc(MerkleCommitmentStatus status);

    long countByStatus(MerkleCommitmentStatus status);
}
