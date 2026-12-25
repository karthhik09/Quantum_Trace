package com.quantumtrace.merkle.service;

import com.quantumtrace.merkle.api.dto.MerkleCommitRequest;
import com.quantumtrace.merkle.api.dto.MerkleCommitmentResponse;
import com.quantumtrace.merkle.api.dto.MerkleProofResponse;

import java.util.List;
import java.util.Optional;

/**
 * Public service contract for Merkle tree commitment management and proof generation.
 * Developer 1 uses {@link #getPendingCommitments()} and {@link #markAnchored(String, String)}
 * when anchoring Merkle roots on Hyperledger Fabric.
 */
public interface MerkleService {

    MerkleCommitmentResponse commitPendingEvidence(MerkleCommitRequest request);

    MerkleProofResponse getProof(String merkleRoot, String evidenceId);

    Optional<MerkleCommitmentResponse> getCommitmentByEvidenceId(String evidenceId);

    List<MerkleCommitmentResponse> getPendingCommitments();

    MerkleCommitmentResponse markAnchored(String merkleRoot, String blockchainTxId);
}
