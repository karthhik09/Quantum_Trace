package com.quantumtrace.merkle.service;

import com.quantumtrace.merkle.domain.MerkleProofStep;
import com.quantumtrace.merkle.domain.SiblingPosition;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MerkleTreeBuilderTest {

    private final MerkleTreeBuilder builder = new MerkleTreeBuilder();
    private final MerkleProofVerifier verifier = new MerkleProofVerifier(builder);
    private final HexFormat hex = HexFormat.of();

    @Test
    void usesDomainSeparationPrefixesForLeavesAndInternalNodes() {
        String digest = sha256("evidence-1");
        String leafHash = builder.computeLeafHash(digest);
        String parentSame = builder.computeParentHash(leafHash, leafHash);

        assertThat(leafHash).hasSize(64).isNotEqualTo(digest);
        assertThat(parentSame).hasSize(64).isNotEqualTo(leafHash);
    }

    @Test
    void singleLeafTreeHasLeafHashAsRootAndEmptyProof() {
        String digest = sha256("single");
        String leafHash = builder.computeLeafHash(digest);

        String root = builder.computeRootFromLeafHashes(List.of(leafHash));
        List<MerkleProofStep> proof = builder.generateProof(List.of(leafHash), 0);

        assertThat(root).isEqualTo(leafHash);
        assertThat(proof).isEmpty();
        assertThat(verifier.verifyProof(digest, root, proof)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4, 5, 6, 7})
    void generatesValidInclusionProofForEveryLeaf(int treeSize) {
        List<String> rawDigests = IntStream.range(0, treeSize)
                .mapToObj(i -> sha256("evidence-" + i))
                .toList();
        List<String> leafHashes = rawDigests.stream()
                .map(builder::computeLeafHash)
                .toList();

        String root = builder.computeRootFromLeafHashes(leafHashes);

        for (int i = 0; i < treeSize; i++) {
            List<MerkleProofStep> proof = builder.generateProof(leafHashes, i);
            assertThat(verifier.verifyProof(rawDigests.get(i), root, proof))
                    .as("Proof failed for leaf %d in tree size %d", i, treeSize)
                    .isTrue();
        }
    }

    @Test
    void verifierRejectsTamperedDigestSiblingDirectionOrRoot() {
        List<String> rawDigests = IntStream.range(0, 5).mapToObj(i -> sha256("item-" + i)).toList();
        List<String> leafHashes = rawDigests.stream().map(builder::computeLeafHash).toList();
        String root = builder.computeRootFromLeafHashes(leafHashes);
        List<MerkleProofStep> validProof = builder.generateProof(leafHashes, 2);

        assertThat(verifier.verifyProof(rawDigests.get(2), root, validProof)).isTrue();
        assertThat(verifier.verifyProof(sha256("tampered"), root, validProof)).isFalse();
        assertThat(verifier.verifyProof(rawDigests.get(2), sha256("wrong-root"), validProof)).isFalse();

        MerkleProofStep first = validProof.getFirst();
        SiblingPosition flipped = first.position() == SiblingPosition.LEFT ? SiblingPosition.RIGHT : SiblingPosition.LEFT;
        List<MerkleProofStep> flippedProof = List.of(new MerkleProofStep(first.siblingHash(), flipped));
        assertThat(verifier.verifyProof(rawDigests.get(2), root, flippedProof)).isFalse();

        List<MerkleProofStep> tamperedSibling = List.of(new MerkleProofStep(sha256("fake-sibling"), first.position()));
        assertThat(verifier.verifyProof(rawDigests.get(2), root, tamperedSibling)).isFalse();
    }

    @Test
    void rejectsEmptyOrInvalidLeafHashes() {
        assertThatThrownBy(() -> builder.computeRootFromLeafHashes(List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> builder.computeLeafHash("not-a-sha256"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> builder.computeLeafHash("z".repeat(64)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private String sha256(String text) {
        try {
            return hex.formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        }
    }
}
