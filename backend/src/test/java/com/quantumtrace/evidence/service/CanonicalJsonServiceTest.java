package com.quantumtrace.evidence.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.quantumtrace.evidence.domain.EvidenceEnvelope;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CanonicalJsonServiceTest {

    private final CanonicalJsonService service = new CanonicalJsonService();
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void sortsKeysAndRemovesWhitespaceDeterministically() {
        String jsonA = "{ \"b\": 2, \"a\": { \"d\": true, \"c\": 1 } }";
        String jsonB = "{\"a\":{\"c\":1,\"d\":true},\"b\":2}";

        assertThat(service.canonicalizeJson(jsonA)).isEqualTo(jsonB);
        assertThat(service.canonicalizeJsonToUtf8(jsonA))
                .isEqualTo(jsonB.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void normalizesNumbersAccordingToRfc8785() {
        String raw = "{\"zero\":-0.0,\"intFloat\":1.0,\"exp\":1e2,\"neg\":-10.0}";
        String canonical = service.canonicalizeJson(raw);

        assertThat(canonical).isEqualTo("{\"exp\":100,\"intFloat\":1,\"neg\":-10,\"zero\":0}");
    }

    @Test
    void sortsKeysByUtf16CodeUnitsPerRfc8785() {
        // Per RFC 8785 Section 3.2.3: U+0061 ('a') < U+00E9 ('é') < U+00F6 ('ö') < U+20AC ('€') < U+D83D (😀) < U+FB33
        String raw = "{\"\\u20ac\":\"Euro Sign\",\"\\r\":\"Carriage Return\",\"\\ufb33\":\"Hebrew\",\"1\":\"One\",\"😀\":\"Emoji\",\"\\u00f6\":\"o umlaut\",\"\\u0080\":\"Control\"}";
        String canonical = service.canonicalizeJson(raw);

        assertThat(canonical.indexOf("\"\\r\"")).isLessThan(canonical.indexOf("\"1\""));
        assertThat(canonical.indexOf("\"1\"")).isLessThan(canonical.indexOf("\"\u0080\""));
        assertThat(canonical.indexOf("\"\u0080\"")).isLessThan(canonical.indexOf("\"\u00f6\""));
        assertThat(canonical.indexOf("\"\u00f6\"")).isLessThan(canonical.indexOf("\"€\""));
        assertThat(canonical.indexOf("\"€\"")).isLessThan(canonical.indexOf("\"😀\""));
        assertThat(canonical.indexOf("\"😀\"")).isLessThan(canonical.indexOf("\"\ufb33\""));
    }

    @Test
    void canonicalizesEvidenceEnvelopeWithUtcTimestampAndOmitsNullSignature() throws Exception {
        EvidenceEnvelope envelope = new EvidenceEnvelope(
                EvidenceEnvelope.CURRENT_VERSION,
                "ev-1",
                "batch-1",
                "event-1",
                "org-1",
                "BATCH_TRANSFER",
                Instant.parse("2026-12-24T16:30:00Z"),
                CanonicalJsonService.CANONICALIZATION_SPEC,
                HashingService.ALGORITHM,
                null,
                mapper.readTree("{\"tempC\":4.0,\"note\":null,\"humidity\":60}")
        );

        String canonical = service.canonicalize(envelope);

        assertThat(canonical).doesNotContain("\"signature\"");
        assertThat(canonical).contains("\"eventTimestamp\":\"2026-12-24T16:30:00Z\"");
        assertThat(canonical).contains("\"payload\":{\"humidity\":60,\"note\":null,\"tempC\":4}");
    }

    @Test
    void preservesUnicodeCharactersAndRejectsInvalidJson() {
        String raw = "{\"name\":\"Paracetamol €5\",\"batch\":\"B-01\"}";
        String canonical = service.canonicalizeJson(raw);
        assertThat(canonical).isEqualTo("{\"batch\":\"B-01\",\"name\":\"Paracetamol €5\"}");

        assertThatThrownBy(() -> service.canonicalizeJson("{invalid")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.canonicalizeJson("   ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.canonicalize(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deserializesCanonicalEnvelopeBytes() throws Exception {
        EvidenceEnvelope original = new EvidenceEnvelope(
                EvidenceEnvelope.CURRENT_VERSION,
                "ev-42",
                "batch-7",
                "event-9",
                "org-pharma",
                "RECEIPT",
                Instant.parse("2026-12-24T12:00:00Z"),
                CanonicalJsonService.CANONICALIZATION_SPEC,
                HashingService.ALGORITHM,
                null,
                mapper.readTree("{\"verified\":true}")
        );

        byte[] canonicalBytes = service.canonicalizeToUtf8(original);
        EvidenceEnvelope decoded = service.deserialize(canonicalBytes, EvidenceEnvelope.class);

        assertThat(decoded).isEqualTo(original);
    }
}
