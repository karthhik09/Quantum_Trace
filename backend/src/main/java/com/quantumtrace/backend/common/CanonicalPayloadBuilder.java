package com.quantumtrace.backend.common;

import java.util.Map;
import java.util.TreeMap;

// Builds a deterministic sorted-key JSON payload before hashing and signing.
// Coordinate final RFC 8785 JCS rules with Developer 2 when integrating evidence envelopes.
public final class CanonicalPayloadBuilder {

    public static final String DOMAIN_BATCH_CREATE_V1 = "QUANTUMTRACE:BATCH_CREATE:V1";
    public static final String DOMAIN_HANDOFF_V1 = "QUANTUMTRACE:HANDOFF:V1";
    public static final String DOMAIN_RECEIPT_V1 = "QUANTUMTRACE:RECEIPT:V1";

    private CanonicalPayloadBuilder() {
    }

    public static String toCanonicalJson(Map<String, Object> fields) {
        TreeMap<String, Object> sorted = new TreeMap<>(fields);
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Object> entry : sorted.entrySet()) {
            if (!first) {
                sb.append(',');
            }
            first = false;
            sb.append('"').append(escape(entry.getKey())).append("\":");
            Object val = entry.getValue();
            if (val == null) {
                sb.append("null");
            } else if (val instanceof Number || val instanceof Boolean) {
                sb.append(val);
            } else {
                sb.append('"').append(escape(val.toString())).append('"');
            }
        }
        sb.append('}');
        return sb.toString();
    }

    private static String escape(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }
}

