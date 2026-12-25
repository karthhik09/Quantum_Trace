package com.quantumtrace.merkle.repository;

import com.quantumtrace.merkle.domain.MerkleLeaf;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MerkleLeafRepository extends JpaRepository<MerkleLeaf, String> {

    List<MerkleLeaf> findByCommitmentIdOrderByLeafIndexAsc(String commitmentId);

    Optional<MerkleLeaf> findByCommitmentIdAndEvidenceId(String commitmentId, String evidenceId);

    Optional<MerkleLeaf> findByEvidenceId(String evidenceId);
}
