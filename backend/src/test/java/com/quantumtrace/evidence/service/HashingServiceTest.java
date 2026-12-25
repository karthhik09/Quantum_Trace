package com.quantumtrace.evidence.service;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HashingServiceTest {

    private final HashingService hashingService = new HashingService();

    @Test
    void matchesStandardSha256TestVectors() {
        assertThat(hashingService.sha256Hex(""))
                .isEqualTo("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
        assertThat(hashingService.sha256Hex("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void hashesUtf8BytesDeterministicallyAndDetectsMutations() {
        byte[] original = "{\"a\":1,\"b\":\"€\"}".getBytes(StandardCharsets.UTF_8);
        byte[] mutated = "{\"a\":2,\"b\":\"€\"}".getBytes(StandardCharsets.UTF_8);

        String hash1 = hashingService.sha256Hex(original);
        String hash2 = hashingService.sha256Hex(original);
        String hashMutated = hashingService.sha256Hex(mutated);

        assertThat(hash1).hasSize(64).matches("^[0-9a-f]{64}$");
        assertThat(hash1).isEqualTo(hash2);
        assertThat(hash1).isNotEqualTo(hashMutated);
    }

    @Test
    void rejectsNullInput() {
        assertThatThrownBy(() -> hashingService.sha256Hex((byte[]) null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> hashingService.sha256Hex((String) null)).isInstanceOf(IllegalArgumentException.class);
    }
}
