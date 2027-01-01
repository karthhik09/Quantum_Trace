# QuantumTrace – Evidence Integrity Verification (`verification/`)

> **Owner:** Developer 2  
> **Endpoint:** `POST /api/evidence/{id}/verify`

## 1. Staged Verification Pipeline

Every call reports **separate statuses per stage** and never claims full verification when external services are absent:

| Stage | Checks | Possible Statuses |
|---|---|---|
| `retrieval` | Downloads object from MinIO using PostgreSQL metadata | `PASSED`, `FAILED` |
| `canonicalization` | Deserializes envelope, re-canonicalizes with RFC 8785 (JCS), verifies byte equality | `PASSED`, `FAILED`, `SKIPPED` |
| `sha256Integrity` | Recomputes SHA-256 over retrieved bytes, compares with `evidence_records.sha256_hash` | `PASSED`, `FAILED`, `SKIPPED` |
| `merkleInclusion` | Generates proof & verifies inclusion using `MerkleProofVerifier` against calculated SHA-256 | `PASSED`, `FAILED`, `NOT_COMMITTED`, `SKIPPED` |
| `rootConsistency` | Confirms proof root and leaf digest match persisted commitment | `PASSED`, `FAILED`, `NOT_COMMITTED`, `SKIPPED` |
| `signatureCheck` | Calls `SignatureVerificationPort` (ML-DSA-65) | `PASSED`, `FAILED`, `UNAVAILABLE`, `SKIPPED` |
| `blockchainAnchor` | Calls `BlockchainAnchorReader` (Hyperledger Fabric) | `PASSED`, `FAILED`, `NOT_COMMITTED`, `NOT_ANCHORED`, `UNAVAILABLE`, `SKIPPED` |

### Overall Status Rules
- `FAILED`: Any executed stage returned `FAILED`.
- `VERIFIED_FULL`: All 7 stages returned `PASSED`.
- `VERIFIED_OFFCHAIN_ONLY`: All 5 off-chain stages (`retrieval`, `canonicalization`, `sha256Integrity`, `merkleInclusion`, `rootConsistency`) returned `PASSED`, while `signatureCheck` and/or `blockchainAnchor` are `UNAVAILABLE` / `NOT_ANCHORED`.
- `PARTIAL`: No failures, but one or more off-chain stages are `NOT_COMMITTED`.

## 2. Outbound Ports for Developer 1

Default fallback beans are registered via `@Configuration` (`VerificationPortsConfig`) using `@ConditionalOnMissingBean`. Developer 1 can provide Spring bean implementations without changing `verification/` code:

- `com.quantumtrace.verification.port.SignatureVerificationPort`
- `com.quantumtrace.verification.port.BlockchainAnchorReader`

> **Bug caught & fixed during live verification:** Placing `@ConditionalOnMissingBean` on `@Component` classes caused Spring Boot startup to skip registering the fallbacks. Moving them to `@Bean` methods inside `VerificationPortsConfig` resolved it cleanly.

## 3. Verification Results
- Unit & `@WebMvcTest` tests: `EvidenceVerificationServiceImplTest` (6 cases), `VerificationControllerTest` (2 cases) — all passed (`78/78`).
- Live E2E:
  - Before Merkle commit → `PARTIAL`
  - After Merkle commit (3-leaf tree) → `VERIFIED_OFFCHAIN_ONLY` (5 off-chain stages `PASSED`, signature and Fabric ports `UNAVAILABLE`)
  - With live `pqc-service` (ML-DSA-65) and Hyperledger Fabric `2.5.10` (`BATCH-3001`, see [docs/live-verification.md](live-verification.md)) → `VERIFIED_FULL` (all 7 stages `PASSED`)
  - After MinIO object tampering → `FAILED` (both `sha256Integrity` and `merkleInclusion` failed)
