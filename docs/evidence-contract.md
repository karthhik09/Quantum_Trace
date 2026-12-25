# Evidence & Verification Contract

This document defines the interface contract between the Spring Boot backend and the off-chain evidence, Merkle tree, and verification modules.

## 1. Canonical Payload & Domain Separation

Before hashing or signing, events are serialized as deterministic sorted-key JSON with UTF-8 encoding (target: RFC 8785 JCS).

Domain separators (prepended with `\n` before signing/verifying):
- `QUANTUMTRACE:BATCH_CREATE:V1`
- `QUANTUMTRACE:HANDOFF:V1`
- `QUANTUMTRACE:RECEIPT:V1`

Example canonical event payload:

```json
{"batchId":"BATCH-1001","eventId":"EVT-10001","eventType":"HANDOFF","fromOrg":"ORG-MFG","keyId":"ORG-MFG-KEY-01","quantity":1000,"schemaVersion":1,"signingAlgorithm":"ML-DSA-65","timestamp":"2026-12-25T10:00:00Z","toOrg":"ORG-DIST"}
```

## 2. Evidence Envelope Schema (Off-Chain in MinIO)

```json
{
  "schemaVersion": 1,
  "evidenceId": "EVD-EVT-10001",
  "eventId": "EVT-10001",
  "batchId": "BATCH-1001",
  "eventType": "HANDOFF",
  "signerOrgId": "ORG-MFG",
  "keyId": "ORG-MFG-KEY-01",
  "algorithm": "ML-DSA-65",
  "domainSeparator": "QUANTUMTRACE:HANDOFF:V1",
  "canonicalPayload": "...",
  "signatureBase64": "...",
  "contentHashSha256": "<lowercase hex sha256 of envelope bytes>"
}
```

Reference ML-DSA-65 sizes (FIPS 204):
- Public key: 1,952 bytes
- Signature: 3,309 bytes

## 3. Hashing & Merkle Rules

- Hash algorithm: `SHA-256`, lowercase hex encoding (64 chars).
- Leaf hash: `SHA-256(evidenceEnvelopeBytes)` (or agreed domain-prefixed leaf hash before sealing).
- A Merkle proof establishes inclusion in a committed root; it does **not** replace individual ML-DSA-65 signature verification.
- On-chain storage holds only hashes, `evidenceId`, `storageRef`, `merkleRoot`, and compact event metadata.

## 4. Java Integration Boundaries

Evidence and verification modules plug into these interfaces in `backend/src/main/java/com/quantumtrace/backend/`:
- `evidence.service.EvidenceService` (`storeSignedEvidence`, `getEvidenceEnvelope`)
- `verification.service.VerificationService` (`verifyEvent`)

Temporary in-memory stub: `StubEvidenceService` (active when `quantumtrace.stubs.enabled=true` and no `realEvidenceService` bean is registered).

## 5. Planned Evidence Endpoints

- `POST /api/evidence`
- `GET /api/evidence/{evidenceId}`
- `POST /api/evidence/{evidenceId}/verify`
- `POST /api/merkle/commit`
- `GET /api/merkle/{root}/proof/{evidenceId}`

