package com.quantumtrace.merkle.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "merkle_leaves")
public class MerkleLeaf {

    @Id
    @Column(name = "id", length = 64, nullable = false)
    private String id;

    @Column(name = "commitment_id", length = 64, nullable = false)
    private String commitmentId;

    @Column(name = "evidence_id", length = 64, nullable = false, unique = true)
    private String evidenceId;

    @Column(name = "leaf_index", nullable = false)
    private int leafIndex;

    @Column(name = "evidence_sha256", length = 64, nullable = false)
    private String evidenceSha256;

    @Column(name = "leaf_hash", length = 64, nullable = false)
    private String leafHash;

    protected MerkleLeaf() {
        // Required by JPA
    }

    public MerkleLeaf(
            String id,
            String commitmentId,
            String evidenceId,
            int leafIndex,
            String evidenceSha256,
            String leafHash
    ) {
        this.id = id;
        this.commitmentId = commitmentId;
        this.evidenceId = evidenceId;
        this.leafIndex = leafIndex;
        this.evidenceSha256 = evidenceSha256;
        this.leafHash = leafHash;
    }

    public String getId() { return id; }
    public String getCommitmentId() { return commitmentId; }
    public String getEvidenceId() { return evidenceId; }
    public int getLeafIndex() { return leafIndex; }
    public String getEvidenceSha256() { return evidenceSha256; }
    public String getLeafHash() { return leafHash; }
}
