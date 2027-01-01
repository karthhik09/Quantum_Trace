# Live End-to-End Verification (`VERIFIED_FULL`)

Recorded from the live run in GitHub Codespaces (2026-12-29) using:

- Hyperledger Fabric `2.5.10` (`Org1MSP` / `Org2MSP`, channel `quantumtrace`, Go chaincode `quantumtrace`)
- PostgreSQL 16 (Flyway `V1`–`V6`)
- MinIO (`quantumtrace-evidence`)
- `pqc-service` (`liboqs` `0.12.0`, ML-DSA-65)
- Spring Boot backend (`QT_PQC_ENABLED=true`, `QT_FABRIC_ENABLED=true`, `QT_STUBS_ENABLED=false`)

## Summary

| Step | Result |
| :--- | :--- |
| Key generation (`ORG-MFG-01-KEY-01`) | `ML-DSA-65`, `publicKeyBytes: 1952`, `publicKeyHash: 9ba17a88fa05d191b71feb479f920bd286a8320b250957d27fe81b77d579f7b1` |
| Key generation (`ORG-DIST-01-KEY-01`) | `ML-DSA-65`, `publicKeyBytes: 1952`, `publicKeyHash: 9067165af509ed94c89e2fd3cb88f5fa22cc7f7fed48af7f96dcc631b00b60e6` |
| Fabric `RegisterOrganisation` & `RegisterPQCKey` | `status: 200` |
| `POST /api/batches` (`BATCH-3001`) | Real Fabric txId `2eb9c752eae86c51d498119f9ea5aa2161543bdd55a933623ed5ef27f800dfc9` |
| Evidence stored in MinIO | `304d2ff1-994a-4e2b-ab70-b81668edbe44` (`5098` bytes, `RFC8785-JCS`, `SHA-256`) |
| `POST /api/merkle/commit` | Root `3693594209846c07994597868d47d5c3ec389bd22c9b1b58a5716e592f49a137` (`leafCount: 1`, `RFC6962-SHA256-V1`) |
| `POST /api/merkle/anchor` | `status: ANCHORED`, Fabric txId `bdfe8ff4293f6ef6a19f4ebb40f8a5a51c7b60d553f1ccc5b18480d326fd0105`, `failed: []` |
| `POST /api/evidence/304d2ff1-994a-4e2b-ab70-b81668edbe44/verify` | `overallStatus: VERIFIED_FULL` (7/7 stages `PASSED`) |

## Raw Verification Output

```json
{
    "success": true,
    "message": "Verification completed",
    "data": {
        "evidenceId": "304d2ff1-994a-4e2b-ab70-b81668edbe44",
        "overallStatus": "VERIFIED_FULL",
        "storedSha256Hash": "bdf226e1198879de466ed1038f90de46defb9c7124301fef6048a0d4c9a327f1",
        "calculatedSha256Hash": "bdf226e1198879de466ed1038f90de46defb9c7124301fef6048a0d4c9a327f1",
        "merkleRoot": "3693594209846c07994597868d47d5c3ec389bd22c9b1b58a5716e592f49a137",
        "blockchainTxId": "bdfe8ff4293f6ef6a19f4ebb40f8a5a51c7b60d553f1ccc5b18480d326fd0105",
        "stages": {
            "retrieval": {
                "status": "PASSED",
                "detail": "Retrieved 5098 bytes from quantumtrace-evidence"
            },
            "canonicalization": {
                "status": "PASSED",
                "detail": "Stored object matches RFC 8785 (JCS) canonical UTF-8 representation"
            },
            "sha256Integrity": {
                "status": "PASSED",
                "detail": "Computed SHA-256 matches stored digest"
            },
            "merkleInclusion": {
                "status": "PASSED",
                "detail": "Merkle inclusion proof verified against root 3693594209846c07994597868d47d5c3ec389bd22c9b1b58a5716e592f49a137"
            },
            "rootConsistency": {
                "status": "PASSED",
                "detail": "Proof root and leaf digest match persisted Merkle commitment"
            },
            "blockchainAnchor": {
                "status": "PASSED",
                "detail": "Merkle root anchored on Fabric (txId=bdfe8ff4293f6ef6a19f4ebb40f8a5a51c7b60d553f1ccc5b18480d326fd0105)"
            },
            "signatureCheck": {
                "status": "PASSED",
                "detail": "Signature verified: VALID"
            }
        },
        "verifiedAt": "2026-12-29T15:33:27.895196675Z"
    },
    "timestamp": "2026-12-29T15:33:27.895207896Z"
}
```

