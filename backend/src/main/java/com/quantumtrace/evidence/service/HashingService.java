package com.quantumtrace.evidence.service;

import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@Service
public class HashingService {

    public static final String ALGORITHM = "SHA-256";
    private static final HexFormat HEX_FORMAT = HexFormat.of();

    public String sha256Hex(byte[] data) {
        if (data == null) {
            throw new IllegalArgumentException("Input bytes for SHA-256 hashing must not be null");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance(ALGORITHM);
            return HEX_FORMAT.formatHex(digest.digest(data));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 MessageDigest algorithm is unavailable", ex);
        }
    }

    public String sha256Hex(String utf8Text) {
        if (utf8Text == null) {
            throw new IllegalArgumentException("Input text for SHA-256 hashing must not be null");
        }
        return sha256Hex(utf8Text.getBytes(StandardCharsets.UTF_8));
    }
}
