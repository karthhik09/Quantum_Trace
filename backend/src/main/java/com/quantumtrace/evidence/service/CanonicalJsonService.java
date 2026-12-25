package com.quantumtrace.evidence.service;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.erdtman.jcs.JsonCanonicalizer;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Produces deterministic RFC 8785 (JCS) canonical JSON using the maintained
 * {@code io.github.erdtman:java-json-canonicalization} library.
 */
@Service
public class CanonicalJsonService {

    public static final String CANONICALIZATION_SPEC = "RFC8785-JCS";

    private final ObjectMapper objectMapper;

    public CanonicalJsonService() {
        this.objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
                .setSerializationInclusion(JsonInclude.Include.NON_NULL);
    }

    public String canonicalize(Object value) {
        if (value == null) {
            throw new IllegalArgumentException("Value to canonicalize must not be null");
        }
        try {
            String rawJson = objectMapper.writeValueAsString(value);
            return canonicalizeJson(rawJson);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Failed to serialize value to JSON for canonicalization", ex);
        }
    }

    public String canonicalizeJson(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            throw new IllegalArgumentException("JSON input must not be blank");
        }
        try {
            JsonCanonicalizer canonicalizer = new JsonCanonicalizer(rawJson);
            return canonicalizer.getEncodedString();
        } catch (IOException ex) {
            throw new IllegalArgumentException("Failed to canonicalize JSON according to RFC 8785 (JCS)", ex);
        }
    }

    public byte[] canonicalizeToUtf8(Object value) {
        return canonicalize(value).getBytes(StandardCharsets.UTF_8);
    }

    public byte[] canonicalizeJsonToUtf8(String rawJson) {
        return canonicalizeJson(rawJson).getBytes(StandardCharsets.UTF_8);
    }

    public <T> T deserialize(byte[] utf8Json, Class<T> targetType) {
        if (utf8Json == null || utf8Json.length == 0) {
            throw new IllegalArgumentException("JSON bytes must not be empty");
        }
        try {
            return objectMapper.readValue(utf8Json, targetType);
        } catch (IOException ex) {
            throw new IllegalArgumentException("Failed to deserialize evidence envelope JSON", ex);
        }
    }
}
