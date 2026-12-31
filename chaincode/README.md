# QuantumTrace Go Chaincode

Deterministic Hyperledger Fabric chaincode written in Go (`fabric-contract-api-go/v2`).

## Security & Research Boundary

- No external network calls (does not call MinIO, PostgreSQL, or the Python PQC service).
- Stores compact metadata, SHA-256 evidence hashes, storage references, and Merkle roots on-chain — not full ML-DSA-65 signatures or complete evidence documents.
- Uses `ctx.GetStub().GetTxTimestamp()` for deterministic timestamps.
- Enforces caller identity via Fabric MSP ID.

## Functions

1. `RegisterOrganisation`
2. `RegisterPQCKey`
3. `RevokePQCKey`
4. `CreateBatch`
5. `TransferBatch`
6. `ConfirmReceipt`
7. `RegisterEvidence`
8. `CommitMerkleRoot`
9. `GetMerkleCommitment`
10. `GetBatch`
11. `GetBatchHistory`
12. `GetEvidenceMetadata`
13. `VerifyBatchOwnership`

## Run Unit Tests with Docker

```bash
docker run --rm -v "$PWD/chaincode:/app" -v qt-go:/go/pkg/mod -w /app golang:1.22-alpine go test -v ./...
```

## Chaincode-as-a-Service (CCaaS)

`main.go` runs as a CCaaS server (`shim.ChaincodeServer`) when `CHAINCODE_SERVER_ADDRESS` and `CORE_CHAINCODE_ID_NAME` are set, and falls back to `cc.Start()` otherwise. `chaincode/Dockerfile` builds the CCaaS binary as a non-root user on port `9999` (configurable via `CC_SERVER_PORT`).
