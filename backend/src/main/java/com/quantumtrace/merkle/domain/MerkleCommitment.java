package com.quantumtrace.merkle.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "merkle_commitments")
public class MerkleCommitment {

    @Id
    @Column(name = "id", length = 64, nullable = false)
    private String id;

    @Column(name = "merkle_root", length = 64, nullable = false, unique = true)
    private String merkleRoot;

    @Column(name = "hash_algorithm", length = 16, nullable = false)
    private String hashAlgorithm;

    @Column(name = "tree_scheme", length = 32, nullable = false)
    private String treeScheme;

    @Column(name = "leaf_count", nullable = false)
    private int leafCount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 32, nullable = false)
    private MerkleCommitmentStatus status;

    @Column(name = "blockchain_tx_id", length = 128)
    private String blockchainTxId;

    @Column(name = "committed_at", nullable = false)
    private Instant committedAt;

    @Column(name = "anchored_at")
    private Instant anchoredAt;

    protected MerkleCommitment() {
        // Required by JPA
    }

    public MerkleCommitment(
            String id,
            String merkleRoot,
            String hashAlgorithm,
            String treeScheme,
            int leafCount,
            MerkleCommitmentStatus status,
            Instant committedAt
    ) {
        this.id = id;
        this.merkleRoot = merkleRoot;
        this.hashAlgorithm = hashAlgorithm;
        this.treeScheme = treeScheme;
        this.leafCount = leafCount;
        this.status = status;
        this.committedAt = committedAt;
    }

    public void markAnchored(String blockchainTxId, Instant anchoredAt) {
        this.status = MerkleCommitmentStatus.ANCHORED;
        this.blockchainTxId = blockchainTxId;
        this.anchoredAt = anchoredAt;
    }

    public String getId() { return id; }
    public String getMerkleRoot() { return merkleRoot; }
    public String getHashAlgorithm() { return hashAlgorithm; }
    public String getTreeScheme() { return treeScheme; }
    public int getLeafCount() { return leafCount; }
    public MerkleCommitmentStatus getStatus() { return status; }
    public String getBlockchainTxId() { return blockchainTxId; }
    public Instant getCommittedAt() { return committedAt; }
    public Instant getAnchoredAt() { return anchoredAt; }
}
