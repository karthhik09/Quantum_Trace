package com.quantumtrace.merkle.service;

import com.quantumtrace.merkle.domain.MerkleProofStep;
import com.quantumtrace.merkle.domain.SiblingPosition;
import org.springframework.stereotype.Component;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/**
 * Domain-separated SHA-256 Merkle tree (scheme {@value #TREE_SCHEME}).
 * <ul>
 *     <li>Leaf node: {@code SHA-256(0x00 || raw_32byte_evidence_sha256)}</li>
 *     <li>Internal node: {@code SHA-256(0x01 || left_32bytes || right_32bytes)}</li>
 *     <li>Odd leaf handling: unpaired rightmost node is promoted unchanged to the next level</li>
 * </ul>
 */
@Component
public class MerkleTreeBuilder {

    public static final String TREE_SCHEME = "RFC6962-SHA256-V1";
    public static final String HASH_ALGORITHM = "SHA-256";
    private static final byte LEAF_PREFIX = 0x00;
    private static final byte INTERNAL_PREFIX = 0x01;
    private static final int SHA256_BYTES = 32;
    private static final HexFormat HEX = HexFormat.of();

    public String computeLeafHash(String evidenceSha256Hex) {
        byte[] rawDigest = decodeSha256(evidenceSha256Hex, "evidenceSha256");
        byte[] prefixed = new byte[1 + SHA256_BYTES];
        prefixed[0] = LEAF_PREFIX;
        System.arraycopy(rawDigest, 0, prefixed, 1, SHA256_BYTES);
        return sha256Hex(prefixed);
    }

    public String computeParentHash(String leftHashHex, String rightHashHex) {
        byte[] left = decodeSha256(leftHashHex, "leftHash");
        byte[] right = decodeSha256(rightHashHex, "rightHash");
        byte[] prefixed = new byte[1 + SHA256_BYTES + SHA256_BYTES];
        prefixed[0] = INTERNAL_PREFIX;
        System.arraycopy(left, 0, prefixed, 1, SHA256_BYTES);
        System.arraycopy(right, 0, prefixed, 1 + SHA256_BYTES, SHA256_BYTES);
        return sha256Hex(prefixed);
    }

    public String computeRootFromLeafHashes(List<String> leafHashes) {
        List<List<String>> levels = buildLevels(leafHashes);
        return levels.getLast().getFirst();
    }

    public List<MerkleProofStep> generateProof(List<String> leafHashes, int leafIndex) {
        List<List<String>> levels = buildLevels(leafHashes);
        if (leafIndex < 0 || leafIndex >= leafHashes.size()) {
            throw new IllegalArgumentException("leafIndex out of range: " + leafIndex);
        }

        List<MerkleProofStep> steps = new ArrayList<>();
        int index = leafIndex;
        for (int level = 0; level < levels.size() - 1; level++) {
            List<String> current = levels.get(level);
            boolean isRightChild = (index % 2 == 1);
            if (isRightChild) {
                steps.add(new MerkleProofStep(current.get(index - 1), SiblingPosition.LEFT));
            } else if (index + 1 < current.size()) {
                steps.add(new MerkleProofStep(current.get(index + 1), SiblingPosition.RIGHT));
            }
            // If index is even and has no right sibling, it is promoted unchanged with no proof step.
            index /= 2;
        }
        return List.copyOf(steps);
    }

    private List<List<String>> buildLevels(List<String> leafHashes) {
        if (leafHashes == null || leafHashes.isEmpty()) {
            throw new IllegalArgumentException("Cannot build a Merkle tree with zero leaves");
        }
        for (String hash : leafHashes) {
            decodeSha256(hash, "leafHash");
        }

        List<List<String>> levels = new ArrayList<>();
        List<String> currentLevel = new ArrayList<>(leafHashes);
        levels.add(List.copyOf(currentLevel));

        while (currentLevel.size() > 1) {
            List<String> nextLevel = new ArrayList<>((currentLevel.size() + 1) / 2);
            for (int i = 0; i < currentLevel.size(); i += 2) {
                if (i + 1 < currentLevel.size()) {
                    nextLevel.add(computeParentHash(currentLevel.get(i), currentLevel.get(i + 1)));
                } else {
                    // RFC 6962-style promotion: odd rightmost node moves up unchanged.
                    nextLevel.add(currentLevel.get(i));
                }
            }
            levels.add(List.copyOf(nextLevel));
            currentLevel = nextLevel;
        }

        return levels;
    }

    private byte[] decodeSha256(String hex, String fieldName) {
        if (hex == null || hex.length() != 64) {
            throw new IllegalArgumentException(fieldName + " must be a 64-character hex SHA-256 digest");
        }
        try {
            return HEX.parseHex(hex.toLowerCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(fieldName + " contains non-hex characters", ex);
        }
    }

    private String sha256Hex(byte[] input) {
        try {
            return HEX.formatHex(MessageDigest.getInstance(HASH_ALGORITHM).digest(input));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }
}
