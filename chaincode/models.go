package main

// Organisation represents a supply-chain participant registered on the ledger.
type Organisation struct {
	OrganisationID   string `json:"organisationId"`
	OrganisationName string `json:"organisationName"`
	OrganisationType string `json:"organisationType"`
	FabricMSPID      string `json:"fabricMspId"`
	Status           string `json:"status"`
	CreatedAt        string `json:"createdAt"`
}

// PQCKeyMetadata stores metadata for an organisation's ML-DSA-65 public key.
// Full private keys are never stored on-chain.
type PQCKeyMetadata struct {
	KeyID          string `json:"keyId"`
	OrganisationID string `json:"organisationId"`
	Algorithm      string `json:"algorithm"`
	PublicKeyRef   string `json:"publicKeyRef"`
	PublicKeyHash  string `json:"publicKeyHash"`
	KeyVersion     int    `json:"keyVersion"`
	Status         string `json:"status"`
	CreatedAt      string `json:"createdAt"`
	RevokedAt      string `json:"revokedAt,omitempty"`
}

// Batch represents the current state of a medicine batch on the ledger.
type Batch struct {
	BatchID           string `json:"batchId"`
	MedicineName      string `json:"medicineName"`
	ManufacturerID    string `json:"manufacturerId"`
	Quantity          int    `json:"quantity"`
	ManufacturingDate string `json:"manufacturingDate"`
	ExpiryDate        string `json:"expiryDate"`
	CurrentOwner      string `json:"currentOwner"`
	PendingReceiver   string `json:"pendingReceiver,omitempty"`
	Status            string `json:"status"`
	CreatedAt         string `json:"createdAt"`
}

// SupplyChainEvent stores compact event metadata linking to off-chain signed evidence.
type SupplyChainEvent struct {
	EventID          string `json:"eventId"`
	BatchID          string `json:"batchId"`
	EventType        string `json:"eventType"`
	FromOrg          string `json:"fromOrg"`
	ToOrg            string `json:"toOrg"`
	Quantity         int    `json:"quantity"`
	KeyID            string `json:"keyId"`
	SigningAlgorithm string `json:"signingAlgorithm"`
	EvidenceID       string `json:"evidenceId"`
	EvidenceHash     string `json:"evidenceHash"`
	TransactionID    string `json:"transactionId"`
	Timestamp        string `json:"timestamp"`
}

// EvidenceMetadata stores an off-chain evidence reference and SHA-256 content hash.
type EvidenceMetadata struct {
	EvidenceID   string `json:"evidenceId"`
	BatchID      string `json:"batchId"`
	EventID      string `json:"eventId"`
	ContentHash  string `json:"contentHash"`
	StorageRef   string `json:"storageRef"`
	MerkleRoot   string `json:"merkleRoot,omitempty"`
	Algorithm    string `json:"algorithm"`
	KeyID        string `json:"keyId"`
	RegisteredAt string `json:"registeredAt"`
}

// MerkleCommitment anchors a sealed Merkle root for a batch of off-chain evidence items.
type MerkleCommitment struct {
	MerkleRoot  string `json:"merkleRoot"`
	BatchSize   int    `json:"batchSize"`
	CommittedBy string `json:"committedBy"`
	TxID        string `json:"txId"`
	CommittedAt string `json:"committedAt"`
}

// Key prefixes used in Fabric world state.
const (
	prefixOrg      = "ORG_"
	prefixKey      = "KEY_"
	prefixBatch    = "BATCH_"
	prefixEvent    = "EVT_"
	prefixHistory  = "HIST_"
	prefixEvidence = "EVD_"
	prefixMerkle   = "MERKLE_"
)

// Status constants.
const (
	orgStatusActive = "ACTIVE"

	keyStatusActive  = "ACTIVE"
	keyStatusRevoked = "REVOKED"

	batchStatusCreated   = "CREATED"
	batchStatusInTransit = "IN_TRANSIT"
	batchStatusReceived  = "RECEIVED"
	batchStatusRecalled  = "RECALLED"

	eventTypeCreated = "CREATED"
	eventTypeHandoff = "HANDOFF"
	eventTypeReceipt = "RECEIPT"
)

