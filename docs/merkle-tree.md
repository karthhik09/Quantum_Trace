# QuantumTrace – Merkle Tree Module (`merkle/`)

> **Owner:** Developer 2  
> **Database Migration:** `V3__create_merkle_tables.sql` (`merkle_commitments`, `merkle_leaves`)

## 1. Cryptographic Scheme (`RFC6962-SHA256-V1`)

Domain-separated SHA-256 hashing prevents second-preimage ambiguity between leaves and internal nodes:

- **Leaf hash:** `SHA-256(0x00 || raw_32byte_evidence_sha256)`
- **Internal node:** `SHA-256(0x01 || left_32bytes || right_32bytes)`
- **Odd-leaf rule:** Unpaired rightmost nodes are promoted unchanged to the next level (RFC 6962-style; no duplicate-node hashing).
- **Single-leaf tree:** `merkleRoot == leafHash`, `proofSteps == []`.
- **Leaf ordering:** Deterministic order at commit time: `(created_at ASC, evidence_id ASC)`.
- **Proof direction:** Each proof step `{ "siblingHash": "<64-hex>", "position": "LEFT" | "RIGHT" }` specifies whether `siblingHash` goes on the left or right of the running hash.
- **Independent verification:** `MerkleProofVerifier` verifies any proof without database or MinIO access.

## 2. Database Tables (`V3__create_merkle_tables.sql`)

- **`merkle_commitments`**: `id` (PK), `merkle_root` (UNIQUE `VARCHAR(64)`), `hash_algorithm`, `tree_scheme`, `leaf_count` (`> 0`), `status` (`COMMITTED`, `ANCHORED`, `FAILED`), `blockchain_tx_id` (nullable), `committed_at`, `anchored_at` (nullable).
- **`merkle_leaves`**: `id` (PK), `commitment_id` (FK → `merkle_commitments`), `evidence_id` (FK → `evidence_records`, UNIQUE so each record belongs to at most one commitment), `leaf_index`, `evidence_sha256`, `leaf_hash`.

## 3. REST Endpoints

### `POST /api/merkle/commit`
- Optional request body: `{ "batchId": "batch-001", "maxLeaves": 100 }` (empty body commits up to `1000` eligible `STORED` uncommitted evidence records).
- Returns `201 Created` with `ApiResponse<MerkleCommitmentResponse>`, or `409 Conflict` if no eligible uncommitted evidence exists.

### `GET /api/merkle/{root}/proof/{evidenceId}`
- Returns `200 OK` with `ApiResponse<MerkleProofResponse>` (`merkleRoot`, `evidenceId`, `evidenceSha256`, `leafHash`, `leafIndex`, `treeSize`, `hashAlgorithm`, `treeScheme`, `proofSteps`, `committedAt`), or `404 Not Found`.

## 4. Developer 1 Integration Contract

```java
public interface MerkleService {
    MerkleCommitmentResponse commitPendingEvidence(MerkleCommitRequest request);
    MerkleProofResponse getProof(String merkleRoot, String evidenceId);
    Optional<MerkleCommitmentResponse> getCommitmentByEvidenceId(String evidenceId);
    List<MerkleCommitmentResponse> getPendingCommitments();
    MerkleCommitmentResponse markAnchored(String merkleRoot, String blockchainTxId);
}
```

Developer 1 polls/reads `getPendingCommitments()`, writes the Merkle root to Hyperledger Fabric, and invokes `markAnchored(root, txId)`.

## 5. Verification Results
- Unit & `@WebMvcTest` tests: `MerkleTreeBuilderTest` (sizes 1–7, domain separation, tamper rejection), `MerkleServiceImplTest`, `MerkleControllerTest` — all passed as part of `78/78`.
- Live PostgreSQL + MinIO E2E (3-leaf odd tree):
  - `POST /api/merkle/commit` → `201 Created`, root `a87844acfe614c35c6d194d8c3dc9ac5eb267c7521108a692b941ace90504b9f`, `RFC6962-SHA256-V1`
  - `GET /api/merkle/{root}/proof/{evidenceId}` → leaf 0 (`2` steps), leaf 1 (`2` steps), odd promoted leaf 2 (`1` step).
