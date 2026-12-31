# QuantumTrace

Prototype backend for a storage-efficient post-quantum cryptographic framework for pharmaceutical supply-chain traceability.

Uses **ML-DSA-65 (NIST FIPS 204)** for application-level event signatures, **MinIO** for off-chain signed evidence storage, **PostgreSQL** for supporting metadata, **RFC 6962 SHA-256 Merkle trees** for batched commitments, and **Hyperledger Fabric** (Go chaincode) for immutable commitments of hashes, evidence references, and Merkle roots.

> Research prototype note: `liboqs` is used for ML-DSA-65 operations. Fabric's native MSP and TLS layer use conventional cryptography in this setup.

## Repository Layout

- `backend/` — Spring Boot 3.4.4 (Java 21) modular monolith with Flyway migrations (`V1`–`V6`), REST APIs, and OpenAPI/Swagger UI
  - `organisation/`, `batch/`, `transfer/` — organisation registration, PQC key metadata, batch creation, ownership transfer, receipt confirmation, and history
  - `pqc/` — `PqcClient` interface, `HttpPqcClient`, `PqcSignatureVerificationAdapter`, and fallback `StubPqcClient`
  - `blockchain/` — `FabricGatewayService` (`fabric-gateway:1.7.1`, `grpc:1.69.0`, `protobuf-java:4.29.2`), `FabricBlockchainAnchorReader`, `MerkleAnchoringService`, `MerkleAnchorController`, and fallback `StubFabricGatewayService`
  - `evidence/`, `storage/` — RFC 8785 JCS canonicalization, SHA-256 hashing, MinIO object storage, and replica tracking
  - `merkle/` — RFC 6962 domain-separated SHA-256 Merkle tree, commitments, and inclusion proofs
  - `verification/` — staged independent evidence verification (`retrieval`, `canonicalization`, `sha256Integrity`, `merkleInclusion`, `rootConsistency`, `blockchainAnchor`, `signatureCheck`)
  - `metrics/` — storage consumption, Merkle commitment, and replica metrics
- `pqc-service/` — isolated Python FastAPI service wrapping `liboqs` for ML-DSA-65 key generation, signing, verification, and revocation
- `chaincode/` — deterministic Go smart contract (`fabric-contract-api-go/v2`) supporting both standard and CCaaS deployment
- `blockchain/` — helper scripts (`network-up.sh`, `network-down.sh`) and setup guide for the 2-org Fabric `test-network`
- `docs/` — design and contract docs (`evidence-contract.md`, `evidence-storage.md`, `evidence-verification.md`, `merkle-tree.md`, `storage-metrics.md`)
- `docker-compose.yml` — runs `postgres:16-alpine`, `minio`, `minio-init`, and profile-gated `pqc-service` (`--profile pqc`)

## Database Migrations (Flyway)

Located in `backend/src/main/resources/db/migration/`:

- `V1__init_baseline.sql`
- `V2__create_evidence_records.sql`
- `V3__create_merkle_tables.sql`
- `V4__create_evidence_replicas.sql`
- `V5__init_organisation_and_pqc_keys.sql`
- `V6__init_batches_and_transfer_events.sql`

## Quick Start (Docker)

### 1. Start PostgreSQL and MinIO

```bash
docker compose up -d postgres minio minio-init
```

MinIO Console: `http://localhost:9001` (default dev credentials are in `.env.example` / `docker-compose.yml`).

### 2. Optional: Start the ML-DSA-65 PQC Service

```bash
docker compose --profile pqc up -d --build pqc-service
curl http://localhost:8000/health
```

### 3. Run the Backend in Docker

Uses the Compose network with stub PQC/Fabric by default:

```bash
docker run --rm -it \
  --name quantumtrace-backend \
  --network quantum_trace_quantumtrace-network \
  -p 8080:8080 \
  -e DB_URL=jdbc:postgresql://postgres:5432/quantumtrace \
  -e DB_USERNAME=quantumtrace \
  -e DB_PASSWORD=quantumtrace_dev_password \
  -e MINIO_ENDPOINT=http://minio:9000 \
  -e MINIO_ACCESS_KEY=quantumtrace_minio \
  -e MINIO_SECRET_KEY=quantumtrace_minio_dev_password \
  -e MINIO_BUCKET=quantumtrace-evidence \
  -v "$PWD/backend:/app" \
  -v qt-m2:/root/.m2 \
  -w /app \
  maven:3.9-eclipse-temurin-21-alpine \
  mvn -B spring-boot:run
```

Enable live PQC by adding `-e QT_PQC_ENABLED=true -e PQC_SERVICE_URL=http://pqc-service:8000`.
Enable live Hyperledger Fabric by setting `QT_FABRIC_ENABLED=true` along with `FABRIC_MSP_ID`, `FABRIC_CHANNEL_NAME`, `FABRIC_CHAINCODE_NAME`, `FABRIC_PEER_ENDPOINT`, `FABRIC_OVERRIDE_AUTH`, `FABRIC_CERT_PATH`, `FABRIC_KEY_PATH`, and `FABRIC_TLS_CERT_PATH`.

Health check: `http://localhost:8080/actuator/health`
Swagger UI: `http://localhost:8080/swagger-ui.html`

## Hyperledger Fabric Network

See [blockchain/README.md](blockchain/README.md) for installing Fabric `2.5.10` and running `./blockchain/scripts/network-up.sh` (defaults to CCaaS mode via `chaincode/Dockerfile`).

## REST API Endpoints

### Organisations & PQC Keys
- `POST /api/organisations`
- `GET /api/organisations`
- `GET /api/organisations/{organisationId}`
- `POST /api/organisations/{organisationId}/keys`
- `GET /api/organisations/{organisationId}/keys`
- `POST /api/organisations/{organisationId}/keys/{keyId}/revoke`

### Batches & Transfers
- `POST /api/batches`
- `GET /api/batches`
- `GET /api/batches/{batchId}`
- `GET /api/batches/{batchId}/history`
- `POST /api/batches/{batchId}/transfer`
- `POST /api/batches/{batchId}/receive`

### Evidence & Verification
- `POST /api/evidence`
- `GET /api/evidence/{id}`
- `POST /api/evidence/{id}/verify`

### Merkle Tree & Anchoring
- `POST /api/merkle/commit`
- `GET /api/merkle/{root}/proof/{evidenceId}`
- `POST /api/merkle/anchor`
- `POST /api/merkle/{root}/anchor`

### Metrics
- `GET /api/metrics/storage`

## Running Tests (Docker)

Backend (Java 21 / Maven):

```bash
docker run --rm -v "$PWD/backend:/app" -v qt-m2:/root/.m2 -w /app \
  maven:3.9-eclipse-temurin-21-alpine mvn -B test
```

Go chaincode:

```bash
docker run --rm -v "$PWD/chaincode:/app" -v qt-go:/go/pkg/mod -w /app \
  golang:1.22-alpine go test -v ./...
```

## Git Branches

- `main` — stable releases
- `dev` — shared integration branch
- Core / blockchain branches:
  - `feature/backend-api` — Spring Boot foundation, organisation, batch, and transfer APIs
  - `feature/pqc-integration` — FastAPI ML-DSA-65 service and Java `RestClient` adapter
  - `feature/chaincode` — deterministic Go smart contract and unit tests
  - `feature/fabric-network` — Fabric `test-network` scripts, evidence contract doc, and initial README
  - `feature/backend-integration` — merged core backend and evidence/Merkle/verification stacks under `com.quantumtrace`
  - `feature/fabric-gateway` — Fabric Gateway Java client, `FabricBlockchainAnchorReader`, and `GetMerkleCommitment` query
  - `feature/merkle-anchoring` — `MerkleAnchoringService`, anchoring endpoints, reconciliation, and 502 error handling
  - `fix/protobuf-fabric-gateway` — pins `protobuf-java:4.29.2` for Fabric Gateway compatibility
  - `feature/fabric-error-handling` — returns 502 on Fabric failures in batch/transfer flows and logs orphaned evidence IDs
  - `feature/chaincode-ccaas` — adds dual-mode CCaaS support, multi-stage `chaincode/Dockerfile`, and CCaaS default in `network-up.sh`
- Evidence / storage / verification branches:
  - `feature/evidence-storage` — MinIO storage, RFC 8785 JCS canonicalization, SHA-256 evidence APIs
  - `feature/merkle-tree` — domain-separated SHA-256 Merkle tree, commitments, proofs, and Flyway `V3`
  - `feature/evidence-verification` — staged evidence verification and pluggable verification ports
  - `feature/storage-metrics` — storage metrics, replica tracking, recovery service, and Flyway `V4`
