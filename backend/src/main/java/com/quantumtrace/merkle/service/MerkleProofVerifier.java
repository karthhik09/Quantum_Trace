package com.quantumtrace.merkle.service;

import com.quantumtrace.merkle.domain.MerkleProofStep;
import com.quantumtrace.merkle.domain.SiblingPosition;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Independent verifier for domain-separated Merkle inclusion proofs.
 * Requires no database or MinIO access.
 */
@Component
public class MerkleProofVerifier {

    private final MerkleTreeBuilder treeBuilder;

    public MerkleProofVerifier(MerkleTreeBuilder treeBuilder) {
        this.treeBuilder = treeBuilder;
    }

    public boolean verifyProof(
            String evidenceSha256Hex,
            String expectedMerkleRootHex,
            List<MerkleProofStep> steps
    ) {
        if (evidenceSha256Hex == null || expectedMerkleRootHex == null || steps == null) {
            return false;
        }
        try {
            String runningHash = treeBuilder.computeLeafHash(evidenceSha256Hex);
            for (MerkleProofStep step : steps) {
                if (step == null || step.siblingHash() == null || step.position() == null) {
                    return false;
                }
                if (step.position() == SiblingPosition.LEFT) {
                    runningHash = treeBuilder.computeParentHash(step.siblingHash(), runningHash);
                } else {
                    runningHash = treeBuilder.computeParentHash(runningHash, step.siblingHash());
                }
            }
            return runningHash.equalsIgnoreCase(expectedMerkleRootHex);
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
}
