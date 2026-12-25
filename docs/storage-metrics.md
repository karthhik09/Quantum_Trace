# QuantumTrace – Storage Metrics, Replica Tracking & Recovery (`metrics/`, `storage/`)

> **Owner:** Developer 2  
> **Database Migration:** `V4__create_evidence_replicas.sql` (`evidence_replicas`)  
> **Endpoint:** `GET /api/metrics/storage`

## 1. Implemented vs. Planned Scope

| Capability | Status |
|---|---|
| `evidence_replicas` PostgreSQL tracking table | **Implemented** |
| Automatic `primary` replica registration on evidence upload | **Implemented** |
| `ReplicaService.verifyReplica(evidenceId, node)` (missing & SHA-256 corruption detection) | **Implemented** |
| `ReplicaService.recoverReplica(evidenceId, targetNode)` (single-object restore from verified healthy replica) | **Implemented** |
| `GET /api/metrics/storage` (object counts, byte totals, status breakdowns, Merkle stats, replica health, overhead & replication factor) | **Implemented** |
| Multi-node distributed MinIO erasure coding & cross-region replication | **Planned** (production deployment) |
| Automated background replica verification & healing scheduler | **Planned** |

## 2. Database Table (`V4__create_evidence_replicas.sql`)

- `id` (PK), `evidence_id` (FK → `evidence_records`, `ON DELETE CASCADE`), `storage_node`, `bucket_name`, `object_key`, `sha256_hash` (`VARCHAR(64)`, check len 64), `size_bytes` (`>= 0`), `status` (`AVAILABLE`, `CORRUPTED`, `MISSING`, `PENDING`), `last_verified_at`, `created_at`.
- Unique constraint: `(evidence_id, storage_node)`.
- Indexes: `evidence_id`, `status`, `storage_node`.

## 3. REST Endpoint: `GET /api/metrics/storage`

Sample live response (3 stored evidence objects, 1 uncommitted Merkle root, 3 primary replicas):
```json
{
  "totalEvidenceObjects": 3,
  "totalPayloadBytes": 1353,
  "averageObjectSizeBytes": 451.0,
  "evidenceStorageStatusBreakdown": { "STORED": 3 },
  "merkleCommitments": {
    "totalCommitments": 1,
    "committedPendingAnchor": 1,
    "anchored": 0,
    "failed": 0
  },
  "replicas": {
    "totalReplicas": 3,
    "totalReplicaBytes": 1353,
    "statusBreakdown": { "AVAILABLE": 3 }
  },
  "efficiency": {
    "replicationOverheadBytes": 0,
    "replicationFactor": 1.0,
    "replicationScopeNote": "Tracks persisted object replicas and supports single-object recovery from healthy replicas. Distributed multi-node MinIO erasure coding and automated healing are planned for production."
  }
}
```

## 4. Verification Results
- Unit & `@WebMvcTest` tests: `ReplicaServiceTest` (4 cases), `StorageMetricsServiceImplTest` (2 cases), `StorageMetricsControllerTest` (1 case) — all passed (`78/78`).
- Live E2E: `GET /api/metrics/storage` matched exact DB/MinIO state (`3` objects, `1353` bytes, `1` commitment, `3` `AVAILABLE` replicas, `replicationFactor: 1.0`).
