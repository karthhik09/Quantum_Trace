# QuantumTrace PQC Service

Isolated FastAPI service providing **ML-DSA-65 (NIST FIPS 204)** key generation, signing, verification, and key revocation metadata via `liboqs`.

Note: `liboqs` is used as a research prototype dependency, not as a certified production HSM. Private keys stay inside the isolated `/data/keys` Docker volume and are never returned by API endpoints.

## Run with Docker Compose

```bash
docker compose --profile pqc up --build pqc-service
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

