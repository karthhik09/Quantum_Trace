# QuantumTrace Backend

Spring Boot `3.4.4` (Java `21`) modular monolith backing the QuantumTrace pharmaceutical supply-chain traceability API.

## Modules (`com.quantumtrace`)

- `organisation/` — organisation registration and PQC key metadata
- `batch/` — medicine batch creation, lookup, and paginated history
- `transfer/` — ownership transfer and receipt confirmation (with idempotency keys)
- `pqc/` — `PqcClient`, `HttpPqcClient`, `PqcSignatureVerificationAdapter`, and `StubPqcClient`
- `blockchain/` — `FabricGatewayService`, `FabricBlockchainAnchorReader`, `MerkleAnchoringService`, `MerkleAnchorController`, and `StubFabricGatewayService`
- `evidence/`, `storage/` — RFC 8785 JCS canonicalization, SHA-256 hashing, MinIO object storage, and replicas
- `merkle/` — RFC 6962 SHA-256 Merkle commitments and inclusion proofs
- `verification/` — 7-stage independent evidence verification
- `metrics/` — storage, Merkle commitment, and replica metrics
- `common/`, `config/`, `exception/` — shared response envelopes, `CanonicalPayloadBuilder`, OpenAPI config, fallback stub config, and `GlobalExceptionHandler`

## Database Migrations

Flyway SQL migrations in `src/main/resources/db/migration/` (`V1`–`V6`).

## Key Environment Variables

| Variable | Default | Purpose |
| :--- | :--- | :--- |
| `DB_URL` | `jdbc:postgresql://localhost:5432/quantumtrace` | PostgreSQL JDBC URL |
| `DB_USERNAME` / `DB_PASSWORD` | `quantumtrace` / `quantumtrace_dev_password` | PostgreSQL credentials |
| `MINIO_ENDPOINT` | `http://localhost:9000` | MinIO S3 endpoint |
| `MINIO_BUCKET` | `quantumtrace-evidence` | Evidence bucket |
| `QT_STUBS_ENABLED` | `true` | Enables fallback PQC/Fabric stubs when real beans are disabled |
| `QT_PQC_ENABLED` | `false` | Enables `HttpPqcClient` and `PqcSignatureVerificationAdapter` |
| `PQC_SERVICE_URL` | `http://localhost:8000` | Python FastAPI PQC service URL |
| `QT_FABRIC_ENABLED` | `false` | Enables `HyperledgerFabricGatewayService` and `FabricBlockchainAnchorReader` |

When `QT_FABRIC_ENABLED=true`, `FABRIC_CERT_PATH`, `FABRIC_KEY_PATH`, `FABRIC_TLS_CERT_PATH`, and `FABRIC_OVERRIDE_AUTH` are required.

## Run Tests (Docker)

```bash
docker run --rm -v "$PWD:/app" -v qt-m2:/root/.m2 -w /app \
  maven:3.9-eclipse-temurin-21-alpine mvn -B test
```

## Run App (Docker)

Start `postgres` and `minio` from the repo root with `docker compose up -d postgres minio minio-init`, then run:

```bash
docker run --rm -it --network quantum_trace_quantumtrace-network -p 8080:8080 \
  -e DB_URL=jdbc:postgresql://postgres:5432/quantumtrace \
  -e MINIO_ENDPOINT=http://minio:9000 \
  -v "$PWD:/app" -v qt-m2:/root/.m2 -w /app \
  maven:3.9-eclipse-temurin-21-alpine mvn -B spring-boot:run
```

Swagger UI: `http://localhost:8080/swagger-ui.html`
Health check: `http://localhost:8080/actuator/health`

