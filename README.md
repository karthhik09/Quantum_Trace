# QuantumTrace

Prototype backend for a storage-efficient post-quantum cryptographic framework for pharmaceutical supply-chain traceability.

Uses **ML-DSA-65 (NIST FIPS 204)** for application-level event signatures, off-chain evidence storage (MinIO), and **Hyperledger Fabric** (Go chaincode) for immutable commitments of hashes, evidence references, and Merkle roots.

> Note: This is a research prototype using `liboqs`. Fabric's native MSP/TLS layer uses conventional cryptography in the initial setup.

## Repository Layout

- `backend/` — Spring Boot 4.2.1 (Java 21) REST API, Flyway migrations, integration interfaces & stubs
- `pqc-service/` — Isolated Python FastAPI ML-DSA-65 service (`liboqs`)
- `chaincode/` — Deterministic Go smart contract (`fabric-contract-api-go/v2`) and unit tests
- `blockchain/` — Helper scripts and docs for the 2-org Hyperledger Fabric test network
- `docs/evidence-contract.md` — Evidence-envelope schema, canonicalization, and Merkle rules
- `docker-compose.yml` — Profiled Docker services (keeps Mac disk usage low)

## Quick Start (Docker-First)

Start PostgreSQL only:

```bash
docker compose up -d postgres
```

Run backend tests in Docker (no local JDK/Maven install required):

```bash
docker run --rm -v "$PWD/backend:/app" -v qt-m2:/root/.m2 -w /app maven:3.9-eclipse-temurin-21-alpine mvn -B test
```

Run Go chaincode unit tests in Docker (no local Go install required):

```bash
docker run --rm -v "$PWD/chaincode:/app" -v qt-go:/go/pkg/mod -w /app golang:1.22-alpine go test -v ./...
```

Start the isolated PQC service only when needed:

```bash
docker compose --profile pqc up --build pqc-service
```

## Git Branching

- `main` — stable milestones only
- `dev` — shared integration branch
- Feature branches: `feature/backend-api`, `feature/pqc-integration`, `feature/chaincode`, `feature/fabric-network`

