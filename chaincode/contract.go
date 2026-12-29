package main

import (
	"encoding/json"
	"fmt"
	"time"

	"github.com/hyperledger/fabric-contract-api-go/v2/contractapi"
)

// QuantumTraceContract implements the deterministic supply-chain traceability chaincode.
// It stores only compact metadata, hashes, evidence references, and Merkle roots on-chain.
type QuantumTraceContract struct {
	contractapi.Contract
}

func (c *QuantumTraceContract) txTimestamp(ctx contractapi.TransactionContextInterface) (string, error) {
	ts, err := ctx.GetStub().GetTxTimestamp()
	if err != nil {
		return "", fmt.Errorf("failed to get transaction timestamp: %w", err)
	}
	return time.Unix(ts.Seconds, int64(ts.Nanos)).UTC().Format(time.RFC3339), nil
}

func (c *QuantumTraceContract) callerMSP(ctx contractapi.TransactionContextInterface) (string, error) {
	mspID, err := ctx.GetClientIdentity().GetMSPID()
	if err != nil {
		return "", fmt.Errorf("failed to get caller MSP ID: %w", err)
	}
	return mspID, nil
}

func (c *QuantumTraceContract) getOrganisation(ctx contractapi.TransactionContextInterface, orgID string) (*Organisation, error) {
	raw, err := ctx.GetStub().GetState(prefixOrg + orgID)
	if err != nil {
		return nil, err
	}
	if len(raw) == 0 {
		return nil, fmt.Errorf("organisation not found: %s", orgID)
	}
	var org Organisation
	if err := json.Unmarshal(raw, &org); err != nil {
		return nil, err
	}
	return &org, nil
}

func (c *QuantumTraceContract) requireCallerOwnsOrg(ctx contractapi.TransactionContextInterface, orgID string) (*Organisation, error) {
	org, err := c.getOrganisation(ctx, orgID)
	if err != nil {
		return nil, err
	}
	mspID, err := c.callerMSP(ctx)
	if err != nil {
		return nil, err
	}
	if org.FabricMSPID != mspID {
		return nil, fmt.Errorf("caller MSP %s is not authorised for organisation %s", mspID, orgID)
	}
	return org, nil
}

func (c *QuantumTraceContract) requireActiveKey(ctx contractapi.TransactionContextInterface, orgID, keyID string) (*PQCKeyMetadata, error) {
	raw, err := ctx.GetStub().GetState(prefixKey + keyID)
	if err != nil {
		return nil, err
	}
	if len(raw) == 0 {
		return nil, fmt.Errorf("PQC key not found: %s", keyID)
	}
	var key PQCKeyMetadata
	if err := json.Unmarshal(raw, &key); err != nil {
		return nil, err
	}
	if key.OrganisationID != orgID {
		return nil, fmt.Errorf("key %s does not belong to organisation %s", keyID, orgID)
	}
	if key.Status != keyStatusActive {
		return nil, fmt.Errorf("key %s is not active (status=%s)", keyID, key.Status)
	}
	return &key, nil
}

func (c *QuantumTraceContract) ensureEventUnused(ctx contractapi.TransactionContextInterface, eventID string) error {
	raw, err := ctx.GetStub().GetState(prefixEvent + eventID)
	if err != nil {
		return err
	}
	if len(raw) > 0 {
		return fmt.Errorf("duplicate event ID: %s", eventID)
	}
	return nil
}

func (c *QuantumTraceContract) saveEvent(ctx contractapi.TransactionContextInterface, evt SupplyChainEvent) error {
	data, err := json.Marshal(evt)
	if err != nil {
		return err
	}
	if err := ctx.GetStub().PutState(prefixEvent+evt.EventID, data); err != nil {
		return err
	}

	histKey := prefixHistory + evt.BatchID
	rawHist, err := ctx.GetStub().GetState(histKey)
	if err != nil {
		return err
	}
	var events []SupplyChainEvent
	if len(rawHist) > 0 {
		if err := json.Unmarshal(rawHist, &events); err != nil {
			return err
		}
	}
	events = append(events, evt)
	histBytes, err := json.Marshal(events)
	if err != nil {
		return err
	}
	return ctx.GetStub().PutState(histKey, histBytes)
}

// RegisterOrganisation registers a new organisation associated with the caller's Fabric MSP.
func (c *QuantumTraceContract) RegisterOrganisation(
	ctx contractapi.TransactionContextInterface,
	orgID, orgName, orgType, fabricMSPID string,
) error {
	mspID, err := c.callerMSP(ctx)
	if err != nil {
		return err
	}
	if fabricMSPID != mspID {
		return fmt.Errorf("caller MSP %s cannot register organisation for MSP %s", mspID, fabricMSPID)
	}
	existing, err := ctx.GetStub().GetState(prefixOrg + orgID)
	if err != nil {
		return err
	}
	if len(existing) > 0 {
		return fmt.Errorf("organisation already exists: %s", orgID)
	}
	switch orgType {
	case "MANUFACTURER", "DISTRIBUTOR", "WHOLESALER", "PHARMACY", "AUDITOR":
	default:
		return fmt.Errorf("invalid organisation type: %s", orgType)
	}
	ts, err := c.txTimestamp(ctx)
	if err != nil {
		return err
	}
	org := Organisation{
		OrganisationID:   orgID,
		OrganisationName: orgName,
		OrganisationType: orgType,
		FabricMSPID:      fabricMSPID,
		Status:           orgStatusActive,
		CreatedAt:        ts,
	}
	data, err := json.Marshal(org)
	if err != nil {
		return err
	}
	return ctx.GetStub().PutState(prefixOrg+orgID, data)
}

// RegisterPQCKey records metadata for an organisation's PQC public key.
func (c *QuantumTraceContract) RegisterPQCKey(
	ctx contractapi.TransactionContextInterface,
	keyID, orgID, algorithm, publicKeyRef, publicKeyHash string,
	keyVersion int,
) error {
	if _, err := c.requireCallerOwnsOrg(ctx, orgID); err != nil {
		return err
	}
	existing, err := ctx.GetStub().GetState(prefixKey + keyID)
	if err != nil {
		return err
	}
	if len(existing) > 0 {
		return fmt.Errorf("PQC key already exists: %s", keyID)
	}
	if keyVersion < 1 {
		return fmt.Errorf("keyVersion must be >= 1")
	}
	ts, err := c.txTimestamp(ctx)
	if err != nil {
		return err
	}
	key := PQCKeyMetadata{
		KeyID:          keyID,
		OrganisationID: orgID,
		Algorithm:      algorithm,
		PublicKeyRef:   publicKeyRef,
		PublicKeyHash:  publicKeyHash,
		KeyVersion:     keyVersion,
		Status:         keyStatusActive,
		CreatedAt:      ts,
	}
	data, err := json.Marshal(key)
	if err != nil {
		return err
	}
	return ctx.GetStub().PutState(prefixKey+keyID, data)
}

// RevokePQCKey marks a key as revoked without deleting it so historical signatures remain auditable.
func (c *QuantumTraceContract) RevokePQCKey(
	ctx contractapi.TransactionContextInterface,
	orgID, keyID string,
) error {
	if _, err := c.requireCallerOwnsOrg(ctx, orgID); err != nil {
		return err
	}
	raw, err := ctx.GetStub().GetState(prefixKey + keyID)
	if err != nil {
		return err
	}
	if len(raw) == 0 {
		return fmt.Errorf("PQC key not found: %s", keyID)
	}
	var key PQCKeyMetadata
	if err := json.Unmarshal(raw, &key); err != nil {
		return err
	}
	if key.OrganisationID != orgID {
		return fmt.Errorf("key %s does not belong to organisation %s", keyID, orgID)
	}
	if key.Status == keyStatusRevoked {
		return nil
	}
	ts, err := c.txTimestamp(ctx)
	if err != nil {
		return err
	}
	key.Status = keyStatusRevoked
	key.RevokedAt = ts
	data, err := json.Marshal(key)
	if err != nil {
		return err
	}
	return ctx.GetStub().PutState(prefixKey+keyID, data)
}

// CreateBatch creates a medicine batch owned by the calling manufacturer organisation.
func (c *QuantumTraceContract) CreateBatch(
	ctx contractapi.TransactionContextInterface,
	batchID, medicineName, manufacturerID string,
	quantity int,
	manufacturingDate, expiryDate, eventID, keyID, evidenceID, evidenceHash string,
) error {
	org, err := c.requireCallerOwnsOrg(ctx, manufacturerID)
	if err != nil {
		return err
	}
	if org.OrganisationType != "MANUFACTURER" {
		return fmt.Errorf("only MANUFACTURER organisations can create batches")
	}
	if quantity <= 0 {
		return fmt.Errorf("quantity must be positive")
	}
	if err := c.ensureEventUnused(ctx, eventID); err != nil {
		return err
	}
	key, err := c.requireActiveKey(ctx, manufacturerID, keyID)
	if err != nil {
		return err
	}
	existing, err := ctx.GetStub().GetState(prefixBatch + batchID)
	if err != nil {
		return err
	}
	if len(existing) > 0 {
		return fmt.Errorf("batch already exists: %s", batchID)
	}
	ts, err := c.txTimestamp(ctx)
	if err != nil {
		return err
	}
	batch := Batch{
		BatchID:           batchID,
		MedicineName:      medicineName,
		ManufacturerID:    manufacturerID,
		Quantity:          quantity,
		ManufacturingDate: manufacturingDate,
		ExpiryDate:        expiryDate,
		CurrentOwner:      manufacturerID,
		Status:            batchStatusCreated,
		CreatedAt:         ts,
	}
	batchBytes, err := json.Marshal(batch)
	if err != nil {
		return err
	}
	if err := ctx.GetStub().PutState(prefixBatch+batchID, batchBytes); err != nil {
		return err
	}
	return c.saveEvent(ctx, SupplyChainEvent{
		EventID:          eventID,
		BatchID:          batchID,
		EventType:        eventTypeCreated,
		FromOrg:          manufacturerID,
		ToOrg:            manufacturerID,
		Quantity:         quantity,
		KeyID:            key.KeyID,
		SigningAlgorithm: key.Algorithm,
		EvidenceID:       evidenceID,
		EvidenceHash:     evidenceHash,
		TransactionID:    ctx.GetStub().GetTxID(),
		Timestamp:        ts,
	})
}

// TransferBatch initiates an ownership handoff from the current owner to a registered receiver.
func (c *QuantumTraceContract) TransferBatch(
	ctx contractapi.TransactionContextInterface,
	batchID, eventID, fromOrg, toOrg string,
	quantity int,
	keyID, evidenceID, evidenceHash string,
) error {
	if _, err := c.requireCallerOwnsOrg(ctx, fromOrg); err != nil {
		return err
	}
	if fromOrg == toOrg {
		return fmt.Errorf("cannot transfer batch to the same organisation")
	}
	if _, err := c.getOrganisation(ctx, toOrg); err != nil {
		return fmt.Errorf("invalid receiver organisation %s: %w", toOrg, err)
	}
	if err := c.ensureEventUnused(ctx, eventID); err != nil {
		return err
	}
	key, err := c.requireActiveKey(ctx, fromOrg, keyID)
	if err != nil {
		return err
	}
	batch, err := c.GetBatch(ctx, batchID)
	if err != nil {
		return err
	}
	if batch.CurrentOwner != fromOrg {
		return fmt.Errorf("organisation %s does not own batch %s", fromOrg, batchID)
	}
	if batch.Status == batchStatusInTransit {
		return fmt.Errorf("batch %s is already in transit", batchID)
	}
	if batch.Status == batchStatusRecalled {
		return fmt.Errorf("recalled batch %s cannot be transferred", batchID)
	}
	if quantity != batch.Quantity {
		return fmt.Errorf("transfer quantity %d does not match batch quantity %d", quantity, batch.Quantity)
	}
	ts, err := c.txTimestamp(ctx)
	if err != nil {
		return err
	}
	batch.Status = batchStatusInTransit
	batch.PendingReceiver = toOrg
	batchBytes, err := json.Marshal(batch)
	if err != nil {
		return err
	}
	if err := ctx.GetStub().PutState(prefixBatch+batchID, batchBytes); err != nil {
		return err
	}
	return c.saveEvent(ctx, SupplyChainEvent{
		EventID:          eventID,
		BatchID:          batchID,
		EventType:        eventTypeHandoff,
		FromOrg:          fromOrg,
		ToOrg:            toOrg,
		Quantity:         quantity,
		KeyID:            key.KeyID,
		SigningAlgorithm: key.Algorithm,
		EvidenceID:       evidenceID,
		EvidenceHash:     evidenceHash,
		TransactionID:    ctx.GetStub().GetTxID(),
		Timestamp:        ts,
	})
}

// ConfirmReceipt finalises ownership transfer after the expected receiver confirms receipt.
func (c *QuantumTraceContract) ConfirmReceipt(
	ctx contractapi.TransactionContextInterface,
	batchID, eventID, receiverOrg, keyID, evidenceID, evidenceHash string,
) error {
	if _, err := c.requireCallerOwnsOrg(ctx, receiverOrg); err != nil {
		return err
	}
	if err := c.ensureEventUnused(ctx, eventID); err != nil {
		return err
	}
	key, err := c.requireActiveKey(ctx, receiverOrg, keyID)
	if err != nil {
		return err
	}
	batch, err := c.GetBatch(ctx, batchID)
	if err != nil {
		return err
	}
	if batch.Status != batchStatusInTransit {
		return fmt.Errorf("batch %s is not in transit", batchID)
	}
	if batch.PendingReceiver != receiverOrg {
		return fmt.Errorf("organisation %s is not the expected receiver for batch %s", receiverOrg, batchID)
	}
	ts, err := c.txTimestamp(ctx)
	if err != nil {
		return err
	}
	previousOwner := batch.CurrentOwner
	batch.CurrentOwner = receiverOrg
	batch.PendingReceiver = ""
	batch.Status = batchStatusReceived
	batchBytes, err := json.Marshal(batch)
	if err != nil {
		return err
	}
	if err := ctx.GetStub().PutState(prefixBatch+batchID, batchBytes); err != nil {
		return err
	}
	return c.saveEvent(ctx, SupplyChainEvent{
		EventID:          eventID,
		BatchID:          batchID,
		EventType:        eventTypeReceipt,
		FromOrg:          previousOwner,
		ToOrg:            receiverOrg,
		Quantity:         batch.Quantity,
		KeyID:            key.KeyID,
		SigningAlgorithm: key.Algorithm,
		EvidenceID:       evidenceID,
		EvidenceHash:     evidenceHash,
		TransactionID:    ctx.GetStub().GetTxID(),
		Timestamp:        ts,
	})
}

// RegisterEvidence anchors off-chain evidence metadata and its SHA-256 hash on the ledger.
func (c *QuantumTraceContract) RegisterEvidence(
	ctx contractapi.TransactionContextInterface,
	evidenceID, batchID, eventID, contentHash, storageRef, merkleRoot, algorithm, keyID string,
) error {
	existing, err := ctx.GetStub().GetState(prefixEvidence + evidenceID)
	if err != nil {
		return err
	}
	if len(existing) > 0 {
		return fmt.Errorf("evidence already registered: %s", evidenceID)
	}
	if contentHash == "" || storageRef == "" {
		return fmt.Errorf("contentHash and storageRef are required")
	}
	ts, err := c.txTimestamp(ctx)
	if err != nil {
		return err
	}
	meta := EvidenceMetadata{
		EvidenceID:   evidenceID,
		BatchID:      batchID,
		EventID:      eventID,
		ContentHash:  contentHash,
		StorageRef:   storageRef,
		MerkleRoot:   merkleRoot,
		Algorithm:    algorithm,
		KeyID:        keyID,
		RegisteredAt: ts,
	}
	data, err := json.Marshal(meta)
	if err != nil {
		return err
	}
	return ctx.GetStub().PutState(prefixEvidence+evidenceID, data)
}

// CommitMerkleRoot commits a sealed Merkle root covering a batch of off-chain evidence items.
func (c *QuantumTraceContract) CommitMerkleRoot(
	ctx contractapi.TransactionContextInterface,
	merkleRoot string,
	batchSize int,
) error {
	if merkleRoot == "" || batchSize <= 0 {
		return fmt.Errorf("merkleRoot and positive batchSize are required")
	}
	existing, err := ctx.GetStub().GetState(prefixMerkle + merkleRoot)
	if err != nil {
		return err
	}
	if len(existing) > 0 {
		return fmt.Errorf("merkle root already committed: %s", merkleRoot)
	}
	mspID, err := c.callerMSP(ctx)
	if err != nil {
		return err
	}
	ts, err := c.txTimestamp(ctx)
	if err != nil {
		return err
	}
	commitment := MerkleCommitment{
		MerkleRoot:  merkleRoot,
		BatchSize:   batchSize,
		CommittedBy: mspID,
		TxID:        ctx.GetStub().GetTxID(),
		CommittedAt: ts,
	}
	data, err := json.Marshal(commitment)
	if err != nil {
		return err
	}
	return ctx.GetStub().PutState(prefixMerkle+merkleRoot, data)
}

// GetMerkleCommitment returns an anchored Merkle root commitment by root hash.
func (c *QuantumTraceContract) GetMerkleCommitment(ctx contractapi.TransactionContextInterface, merkleRoot string) (*MerkleCommitment, error) {
	raw, err := ctx.GetStub().GetState(prefixMerkle + merkleRoot)
	if err != nil {
		return nil, err
	}
	if len(raw) == 0 {
		return nil, fmt.Errorf("merkle commitment not found: %s", merkleRoot)
	}
	var commitment MerkleCommitment
	if err := json.Unmarshal(raw, &commitment); err != nil {
		return nil, err
	}
	return &commitment, nil
}

// GetBatch returns the current ledger state for a batch.
func (c *QuantumTraceContract) GetBatch(ctx contractapi.TransactionContextInterface, batchID string) (*Batch, error) {
	raw, err := ctx.GetStub().GetState(prefixBatch + batchID)
	if err != nil {
		return nil, err
	}
	if len(raw) == 0 {
		return nil, fmt.Errorf("batch not found: %s", batchID)
	}
	var batch Batch
	if err := json.Unmarshal(raw, &batch); err != nil {
		return nil, err
	}
	return &batch, nil
}

// GetBatchHistory returns the ordered list of committed events for a batch.
func (c *QuantumTraceContract) GetBatchHistory(ctx contractapi.TransactionContextInterface, batchID string) ([]SupplyChainEvent, error) {
	if _, err := c.GetBatch(ctx, batchID); err != nil {
		return nil, err
	}
	raw, err := ctx.GetStub().GetState(prefixHistory + batchID)
	if err != nil {
		return nil, err
	}
	if len(raw) == 0 {
		return []SupplyChainEvent{}, nil
	}
	var events []SupplyChainEvent
	if err := json.Unmarshal(raw, &events); err != nil {
		return nil, err
	}
	return events, nil
}

// GetEvidenceMetadata returns anchored off-chain evidence metadata by ID.
func (c *QuantumTraceContract) GetEvidenceMetadata(ctx contractapi.TransactionContextInterface, evidenceID string) (*EvidenceMetadata, error) {
	raw, err := ctx.GetStub().GetState(prefixEvidence + evidenceID)
	if err != nil {
		return nil, err
	}
	if len(raw) == 0 {
		return nil, fmt.Errorf("evidence metadata not found: %s", evidenceID)
	}
	var meta EvidenceMetadata
	if err := json.Unmarshal(raw, &meta); err != nil {
		return nil, err
	}
	return &meta, nil
}

// VerifyBatchOwnership checks whether the given organisation currently owns the batch.
func (c *QuantumTraceContract) VerifyBatchOwnership(ctx contractapi.TransactionContextInterface, batchID, orgID string) (bool, error) {
	batch, err := c.GetBatch(ctx, batchID)
	if err != nil {
		return false, err
	}
	return batch.CurrentOwner == orgID, nil
}

