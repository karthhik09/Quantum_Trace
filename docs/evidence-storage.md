# QuantumTrace – Evidence Storage Module (`feature/evidence-storage`)

> **Owner:** Developer 2 (Evidence Management & Verification Backend)  
> **Branch:** `feature/evidence-storage` (branched from `origin/dev`)  
> **Integration Target:** `dev` (pending cross-developer integration after all assigned features are completed independently)

---

## 1. Scope

### Implemented in this feature branch
- Minimal shared Spring Boot 3.4.4 / Java 21 foundation (`pom.xml`, `QuantumTraceApplication`, `application.yml`, `OpenApiConfig`, `ApiResponse`, `ApiErrorResponse`, `GlobalExceptionHandler`).
- PostgreSQL 16 and MinIO Docker Compose setup (`docker-compose.yml`, `.env.example`).
- `ObjectStorageService` interface and `MinioObjectStorageService` implementation (`upload`, `download`, `exists`, `delete`).
- RFC 8785 (JCS) canonical JSON serialization via `io.github.erdtman:java-json-canonicalization:1.1`.
- SHA-256 hashing over exact canonical UTF-8 bytes.
- Flyway migrations `V1__init_baseline.sql` and `V2__create_evidence_records.sql`.
- `EvidenceEnvelope`, `SignatureMetadata`, `EvidenceRecord`, `EvidenceRecordRepository`, `StorageStatus`.
- `EvidenceService` public Java contract and `EvidenceServiceImpl` with idempotency, conflict detection, path-traversal guards, compensating MinIO delete on DB failure, and retrieval integrity verification.
- REST endpoints:
  - `POST /api/evidence`
  - `GET /api/evidence/{id}`
- Unit tests, `@WebMvcTest` controller tests, and verified live PostgreSQL + MinIO end-to-end checks.

### Out of scope (deferred to later Developer 2 branches)
- Merkle tree construction, commitments, and proofs (`feature/merkle-tree`).
- Staged verification workflow & cryptographic ML-DSA-65 signature verification (`feature/evidence-verification`).
- Storage metrics, replica tracking, corruption recovery (`feature/storage-metrics`).
- Blockchain anchoring / Fabric integration / authentication & RBAC (Developer 1).

---

## 2. Dependencies & Local Infrastructure

### Runtime Dependencies (`backend/pom.xml`)
| Dependency | Version | Purpose |
|---|---|---|
| Java | 21 | Runtime & language target |
| Spring Boot Parent | `3.4.4` | Web, Validation, Data JPA, Actuator |
| PostgreSQL JDBC Driver | managed by Boot | Database connectivity |
| Flyway (`flyway-core`, `flyway-database-postgresql`) | managed by Boot | Versioned SQL migrations (`ddl-auto: validate`) |
| `io.minio:minio` | `8.5.17` | S3-compatible object storage client |
| `io.github.erdtman:java-json-canonicalization` | `1.1` | RFC 8785 (JCS) canonical JSON |
| `org.springdoc:springdoc-openapi-starter-webmvc-ui` | `2.8.6` | OpenAPI 3 / Swagger UI (`/swagger-ui.html`) |

### Docker Compose (`docker-compose.yml`)
- `postgres`: `postgres:16-alpine` on port `${DB_PORT:-5432}` with healthcheck (`pg_isready`).
- `minio`: `cgr.dev/chainguard/minio:latest` on ports `${MINIO_API_PORT:-9000}` (S3 API) and `${MINIO_CONSOLE_PORT:-9001}` (console) with healthcheck (`mc ready local`).
- `minio-init`: `cgr.dev/chainguard/minio:latest` (runs `mc mb --ignore-existing` for `${MINIO_BUCKET:-quantumtrace-evidence}`).

> **Registry note:** Docker Hub `minio/minio` and `minio/mc` images returned `pull access denied` and `quay.io/minio/minio` returned `401 Unauthorized` during live verification. `cgr.dev/chainguard/minio:latest` (tested with `RELEASE.2026-12-21T00-09-29Z`) provides both `minio` and `mc` plus `/bin/sh` as a working drop-in replacement. `user: "0:0"` is set on the `minio` service for write access to the Docker named volume `minio_data`.

### Environment Variables (`.env.example`)
| Variable | Default (local dev only) | Used By |
|---|---|---|
| `SERVER_PORT` | `8080` | Spring Boot |
| `DB_NAME` / `DB_PORT` / `DB_URL` | `quantumtrace` / `5432` / `jdbc:postgresql://localhost:5432/quantumtrace` | PostgreSQL / Spring Boot |
| `DB_USERNAME` / `DB_PASSWORD` | `quantumtrace` / `quantumtrace_dev_password` | PostgreSQL / Spring Boot |
| `MINIO_API_PORT` / `MINIO_CONSOLE_PORT` | `9000` / `9001` | MinIO |
| `MINIO_ENDPOINT` | `http://localhost:9000` | Spring Boot |
| `MINIO_ACCESS_KEY` / `MINIO_SECRET_KEY` | `quantumtrace_minio` / `quantumtrace_minio_dev_password` | MinIO / Spring Boot |
| `MINIO_BUCKET` | `quantumtrace-evidence` | MinIO init / Spring Boot |
| `MINIO_SECURE` | `false` | Spring Boot |
| `MINIO_AUTO_CREATE_BUCKET` | `true` | Spring Boot (`MinioBucketInitializer`) |

No `.env` file or production secrets are committed to Git.

---

## 3. Database Schema (Flyway)

| Version | File | Owner / Notes |
|---|---|---|
| `V1` | `backend/src/main/resources/db/migration/V1__init_baseline.sql` | Shared baseline (`SELECT 1;`) |
| `V2` | `backend/src/main/resources/db/migration/V2__create_evidence_records.sql` | Developer 2 — creates `evidence_records` |

Hibernate runs with `spring.jpa.hibernate.ddl-auto: validate` and `spring.jpa.open-in-view: false`.

### Table: `evidence_records`
Metadata only — evidence JSON payloads are stored in MinIO, never in PostgreSQL.

| Column | Type | Nullable | Constraints / Notes |
|---|---|---|---|
| `evidence_id` | `VARCHAR(64)` | NO | Primary key (UUID string) |
| `batch_id` | `VARCHAR(128)` | NO | Indexed (`idx_evidence_batch_id`) |
| `event_id` | `VARCHAR(128)` | NO | Indexed (`idx_evidence_event_id`), unique with `evidence_type` |
| `organisation_id` | `VARCHAR(128)` | NO | Indexed (`idx_evidence_organisation_id`) |
| `evidence_type` | `VARCHAR(64)` | NO | Unique with `event_id` (`uk_evidence_event_type`) |
| `idempotency_key` | `VARCHAR(255)` | NO | Unique (`uk_evidence_idempotency_key`) |
| `event_timestamp` | `TIMESTAMPTZ` | NO | UTC, truncated to microseconds |
| `created_at` | `TIMESTAMPTZ` | NO | Server-assigned UTC persistence timestamp, indexed |
| `updated_at` | `TIMESTAMPTZ` | NO | Server-assigned UTC persistence timestamp |
| `envelope_version` | `VARCHAR(16)` | NO | Currently `"1.0"` |
| `canonicalization_spec` | `VARCHAR(32)` | NO | `"RFC8785-JCS"` |
| `hash_algorithm` | `VARCHAR(16)` | NO | `"SHA-256"` |
| `sha256_hash` | `VARCHAR(64)` | NO | Check `char_length(sha256_hash) = 64`, indexed; `VARCHAR` avoids Hibernate 6 `bpchar` mismatch |
| `payload_size_bytes` | `BIGINT` | NO | Check `>= 0` |
| `object_bucket` | `VARCHAR(128)` | NO | Unique with `object_key` (`uk_evidence_object_ref`) |
| `object_key` | `VARCHAR(512)` | NO | Unique with `object_bucket` |
| `object_etag` | `VARCHAR(128)` | YES | Returned by MinIO `putObject` |
| `storage_status` | `VARCHAR(32)` | NO | `STORED`, `CORRUPTED`, `MISSING`, `FAILED`; indexed |

> **Coordination note for Developer 1:** Versions `V1` and `V2` are reserved. Coordinate future migration numbers (e.g., before merging Developer 1 migrations) so Flyway version numbers do not collide on `dev`.

---

## 4. MinIO Object Storage Convention

- **Default bucket:** `quantumtrace-evidence` (validated/created by both `minio-init` and `MinioBucketInitializer`).
- **Object key format:**
  ```text
  evidence/{organisationId}/{batchId}/{evidenceId}/envelope.json
  ```
- **Content-Type:** `application/json; charset=utf-8`
- **Path-traversal protection:** `batchId`, `eventId`, `organisationId`, and `evidenceType` must match `^[A-Za-z0-9][A-Za-z0-9._-]{0,127}$` (63 max for `evidenceType`) and reject `..`, `/`, and `\`.
- **Service boundary:** `com.quantumtrace.storage.service.ObjectStorageService` decouples evidence logic from the MinIO SDK.
- **Partial-failure handling:**
  - Upload to MinIO occurs first, followed by `repository.saveAndFlush(record)` outside an outer `@Transactional` method.
  - On `DataIntegrityViolationException` (concurrent duplicate race), the just-uploaded MinIO object undergoes best-effort compensating delete and the winning DB row is re-queried to return either `200 OK` (matching hash) or `409 Conflict` (different content).
  - On any other persistence failure, best-effort compensating delete runs and the error is rethrown. If delete also fails, the orphaned object key is logged as `ORPHANED OBJECT: ...`.

---

## 5. Evidence Envelope, Canonical JSON & Hashing Rules

### Envelope Structure (`EvidenceEnvelope`, stored verbatim in MinIO)
```json
{
  "batchId": "batch-001",
  "canonicalizationSpec": "RFC8785-JCS",
  "envelopeVersion": "1.0",
  "eventId": "evt-001",
  "eventTimestamp": "2026-12-25T13:00:00Z",
  "evidenceId": "ef6f1e41-db86-413a-b2a7-613dad71b5c6",
  "evidenceType": "BATCH_TRANSFER",
  "hashAlgorithm": "SHA-256",
  "organisationId": "org-mfg",
  "payload": { "aField": "first", "note": null, "tempC": 4, "zField": "last" },
  "signature": {
    "algorithm": "ML-DSA-65",
    "publicKeyRef": "keys/org-mfg/1",
    "signatureBase64": "c2lnbmF0dXJlLWxpdmU=",
    "signerOrgId": "org-mfg"
  }
}
```

### Canonicalization & Hashing Specification
- **Algorithm:** RFC 8785 JSON Canonicalization Scheme (JCS) via `org.erdtman.jcs.JsonCanonicalizer` (`io.github.erdtman:java-json-canonicalization:1.1`).
- **UTF-8 encoding:** Canonical output is converted to UTF-8 bytes (`StandardCharsets.UTF_8`, no BOM) before hashing and uploading.
- **Number & key normalization:** Handled strictly by RFC 8785 JCS (UTF-16 code unit key order, ECMAScript IEEE-754 numbers such as `4.0 → 4`, `-0.0 → 0`, `1e2 → 100`, no insignificant whitespace).
- **Timestamp handling:** `eventTimestamp` is normalized to UTC and truncated to microseconds (`ChronoUnit.MICROS`) to match PostgreSQL `TIMESTAMPTZ` precision. Server-assigned `createdAt`/`updatedAt` are excluded from the envelope so idempotent re-hashing is deterministic.
- **Null handling:** Optional absent envelope POJO fields (e.g., `signature == null`) are omitted (`JsonInclude.Include.NON_NULL`). Explicit `null` values inside `payload` (`JsonNode`) are preserved per RFC 8785.
- **Duplicate JSON keys:** Rejected (`DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY`).
- **SHA-256 digest:** Computed over the exact canonical UTF-8 bytes of `EvidenceEnvelope`, encoded as lowercase 64-character hex. The digest is stored in PostgreSQL (`sha256_hash`), **not** embedded inside the envelope itself (avoiding circular hashing).
- **Private key safety:** `SignatureMetadata` accepts only `algorithm`, `signerOrgId`, `publicKeyRef`, and `signatureBase64`. Private keys are never accepted or persisted.

---

## 6. REST API Contracts

All successful responses use `ApiResponse<T>`; all error responses use `ApiErrorResponse`.

### `POST /api/evidence`
Uploads, canonicalizes, hashes, stores in MinIO, and persists metadata in PostgreSQL.

- **Idempotency semantics:**
  - `idempotencyKey` is currently an optional **JSON request body field** (not an HTTP `Idempotency-Key` header).
  - If omitted or blank, it defaults to `{eventId}:{evidenceType}`.
  - Duplicate lookups check `idempotencyKey` first, then `(eventId, evidenceType)`.
  - On replay, the service rebuilds `EvidenceEnvelope` using the existing record's `evidenceId` and compares the resulting SHA-256 digest:
    - Matching digest → `200 OK` with `idempotentReplay: true` (no re-upload).
    - Different digest → `409 Conflict` (no overwrite).

- **Request body (`EvidenceUploadRequest`):**
  ```json
  {
    "batchId": "batch-001",
    "eventId": "evt-001",
    "organisationId": "org-mfg",
    "evidenceType": "BATCH_TRANSFER",
    "eventTimestamp": "2026-12-25T13:00:00Z",
    "idempotencyKey": "optional-caller-key",
    "signature": {
      "algorithm": "ML-DSA-65",
      "signerOrgId": "org-mfg",
      "publicKeyRef": "keys/org-mfg/1",
      "signatureBase64": "c2lnbmF0dXJlLWxpdmU="
    },
    "payload": { "tempC": 4.0, "carrier": "ColdLine" }
  }
  ```
- **Responses:**
  - `201 Created` (`Location: /api/evidence/{evidenceId}`) — new evidence stored (`idempotentReplay: false`).
  - `200 OK` — identical idempotent replay (`idempotentReplay: true`).
  - `400 Bad Request` — validation failure, invalid JSON, null payload, or unsupported path characters.
  - `409 Conflict` — duplicate `idempotencyKey` or `(eventId, evidenceType)` with different content.
  - `502 Bad Gateway` — MinIO storage failure (`StorageException`).

### `GET /api/evidence/{id}`
Fetches PostgreSQL metadata, downloads the canonical object from MinIO, recalculates SHA-256 over the exact downloaded bytes, and returns the envelope only if the digest matches.

- **Responses:**
  - `200 OK` — metadata + `envelope` + `integrityCheckPassed: true`.
  - `404 Not Found` — metadata row absent in PostgreSQL or object absent in MinIO.
  - `409 Conflict` — stored MinIO bytes fail SHA-256 comparison (`EvidenceIntegrityException`).
  - `502 Bad Gateway` — MinIO transport failure (`StorageException`).

---

## 7. Java Integration Contract for Developer 1

Developer 1 should depend only on the public interface:

```java
package com.quantumtrace.evidence.service;

public interface EvidenceService {
    EvidenceStoreResult storeEvidence(EvidenceUploadRequest request);
    EvidenceDetailResponse getEvidence(String evidenceId);
}
```

Do not access `EvidenceRecordRepository` or `MinioObjectStorageService` directly from Developer 1 modules.

---

## 8. Contract Decisions to Align with Developer 1 (At Integration Time)

1. **ML-DSA-65 signing payload vs. envelope hash:**  
   `EvidenceEnvelope` includes server-generated `evidenceId` and the `signature` field itself, so Developer 1's ML-DSA-65 signature **cannot** sign the outer `EvidenceEnvelope`. Agree on the exact canonical unsigned byte sequence signed by ML-DSA-65 (e.g., RFC 8785 JCS of `{batchId, eventId, organisationId, evidenceType, eventTimestamp, payload}`) so `feature/evidence-verification` can independently verify signatures.
2. **Idempotency-Key transport:**  
   Confirm whether callers will pass `idempotencyKey` in the JSON body (current implementation) or also expect an HTTP `Idempotency-Key` header.
3. **Field naming & `evidenceType` values:**  
   Confirm exact identifiers (`batchId`, `eventId`, `organisationId`, `evidenceType`) and whether `evidenceType` should become a shared enum.
4. **Caller organisation identity (Auth/RBAC):**  
   Once Developer 1 introduces authentication, confirm whether `organisationId` is derived from the authenticated principal rather than trusted from the request body.
5. **Flyway version numbering:**  
   Reserve `V1` and `V2` for this branch; agree on version numbers before merging migrations into `dev`.
6. **Container image pinning:**  
   Pin `cgr.dev/chainguard/minio` (and `postgres`) to specific digests/tags for reproducible CI and research evaluation.

---

## 9. Verification Summary

### Automated Unit & `@WebMvcTest` Suite
- Initial `evidence-storage` phase (`44/44` passed).
- Final standalone Developer 2 checkpoint (`mvn -f backend/pom.xml -o package`, covering evidence storage, Merkle tree, verification, replicas, and storage metrics): **`BUILD SUCCESS` — `Tests run: 78, Failures: 0, Errors: 0, Skipped: 0`**.
  - `GlobalExceptionHandlerTest` (3)
  - `MinioPropertiesTest` (3), `MinioConfigTest` (1), `MinioBucketInitializerTest` (3)
  - `MinioObjectStorageServiceTest` (8)
  - `CanonicalJsonServiceTest` (6 — incl. RFC 8785 UTF-16 key sorting & number normalization)
  - `HashingServiceTest` (3 — incl. NIST SHA-256 vectors)
  - `EvidenceServiceImplTest` (9 — incl. replay, conflict, compensating delete, race recovery, tampering)
  - `EvidenceControllerTest` (8 — `201`, `200`, `400`, `404`, `409`, `502`)
  - Plus Merkle (`14`), verification (`8`), replica (`4`), and metrics (`3`) test suites — see [merkle-tree.md](merkle-tree.md), [evidence-verification.md](evidence-verification.md), and [storage-metrics.md](storage-metrics.md).

### Live Integration Verification (Docker Desktop `29.10.2`, PostgreSQL `16.16`, MinIO `RELEASE.2026-12-21T00-09-29Z`)
- `docker compose config --quiet` & `docker compose up -d`: **PASSED** (both services healthy, `minio-init` exited `0`).
- Spring Boot boot (`/actuator/health`): **PASSED** (`{"status":"UP"}`).
- Flyway `V1` & `V2` applied + validated; Hibernate `ddl-auto=validate`: **PASSED**.
- `evidence_records` table, 18 columns, PK, 3 unique constraints, 2 check constraints, 6 indexes: **PASSED**.
- `POST /api/evidence` (new, scrambled keys, `4.0` float): **`201 Created`**, `Location` header verified.
- Direct MinIO `mc cat` canonical JSON + independent SHA-256 check: **MATCHED** (`75a2af30d8ee71f229dcce8100fbd8a2ea659824cd66560c43e453ba1fc42f55`).
- `GET /api/evidence/{id}`: **`200 OK`**, `integrityCheckPassed: true`.
- Identical idempotent replay (`4` vs `4.0`, reordered keys): **`200 OK`**, `idempotentReplay: true`, same `evidenceId` & `sha256Hash`.
- Conflicting duplicate (`tempC: 99.0`): **`409 Conflict`**.
- Missing evidence record: **`404 Not Found`**.
- Tampered MinIO object (`{"tampered":true}`): **`409 Conflict`** (hash mismatch reported).
- Missing MinIO object (`mc rm`): **`404 Not Found`**.

### Issues Found & Fixed During Live Verification
1. Replaced unavailable Docker Hub `minio/minio` & `minio/mc` images with `cgr.dev/chainguard/minio:latest` in `docker-compose.yml`.
2. Added `@Autowired` to `EvidenceServiceImpl`'s primary 5-arg constructor to resolve Spring DI ambiguity caused by the package-private 6-arg `Clock` test constructor.

---

## 10. Known Limitations
1. Best-effort compensating delete logs orphaned MinIO objects (`ORPHANED OBJECT: ...`); no background reconciliation job yet.
2. `GET /api/evidence/{id}` returns `409 Conflict` on hash mismatch without mutating `storage_status` in PostgreSQL.
3. `signature` is stored as non-secret metadata only; cryptographic ML-DSA-65 verification is deferred to `feature/evidence-verification`.
4. No authentication/authorization enforcement yet (Developer 1 scope).
