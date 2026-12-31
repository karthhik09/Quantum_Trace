# QuantumTrace PQC Service

Isolated FastAPI service providing **ML-DSA-65 (NIST FIPS 204)** key generation, signing, verification, and key revocation metadata via `liboqs`.

ML-DSA-65 reference sizes:
- Public key: 1,952 bytes
- Signature: 3,309 bytes

Note: `liboqs` is used as a research prototype dependency, not as a certified production HSM. Private keys stay inside the isolated `/data/keys` Docker volume (file mode `0600`) and are never returned by API endpoints.

## Run with Docker Compose

```bash
docker compose --profile pqc up -d --build pqc-service
```

Health check:

```bash
curl http://localhost:8000/health
```

## Endpoints

- `GET /health`
- `POST /api/keys/generate`
- `GET /api/keys/{keyId}`
- `POST /api/keys/{keyId}/revoke`
- `POST /api/sign`
- `POST /api/verify`

Revoked keys are rejected for new `POST /api/sign` calls (`409`), while `POST /api/verify` still verifies historical signatures against the retained public key (`VALID_HISTORICAL_REVOKED_KEY`).
