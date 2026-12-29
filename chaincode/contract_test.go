package main

import (
	"testing"

	"github.com/hyperledger/fabric-chaincode-go/v2/pkg/cid"
	"github.com/hyperledger/fabric-chaincode-go/v2/shim"
	"github.com/hyperledger/fabric-contract-api-go/v2/contractapi"
	"google.golang.org/protobuf/types/known/timestamppb"
)

type mockStub struct {
	shim.ChaincodeStubInterface
	state map[string][]byte
	txID  string
	ts    *timestamppb.Timestamp
}

func newMockStub() *mockStub {
	return &mockStub{
		state: make(map[string][]byte),
		txID:  "tx-1",
		ts:    &timestamppb.Timestamp{Seconds: 1798180000, Nanos: 0},
	}
}

func (m *mockStub) GetState(key string) ([]byte, error) {
	val, ok := m.state[key]
	if !ok {
		return nil, nil
	}
	cp := make([]byte, len(val))
	copy(cp, val)
	return cp, nil
}

func (m *mockStub) PutState(key string, value []byte) error {
	cp := make([]byte, len(value))
	copy(cp, value)
	m.state[key] = cp
	return nil
}

func (m *mockStub) GetTxID() string {
	return m.txID
}

func (m *mockStub) GetTxTimestamp() (*timestamppb.Timestamp, error) {
	return m.ts, nil
}

type mockIdentity struct {
	cid.ClientIdentity
	mspID string
}

func (m *mockIdentity) GetMSPID() (string, error) {
	return m.mspID, nil
}

type mockContext struct {
	contractapi.TransactionContext
	stub *mockStub
	id   *mockIdentity
}

func (m *mockContext) GetStub() shim.ChaincodeStubInterface {
	return m.stub
}

func (m *mockContext) GetClientIdentity() cid.ClientIdentity {
	return m.id
}

func newCtx(stub *mockStub, mspID, txID string) *mockContext {
	stub.txID = txID
	return &mockContext{
		stub: stub,
		id:   &mockIdentity{mspID: mspID},
	}
}

func TestFullSupplyChainLifecycle(t *testing.T) {
	cc := &QuantumTraceContract{}
	stub := newMockStub()

	// Register manufacturer (Org1MSP) and distributor (Org2MSP).
	if err := cc.RegisterOrganisation(newCtx(stub, "Org1MSP", "tx-1"), "ORG-MFG", "Acme Pharma", "MANUFACTURER", "Org1MSP"); err != nil {
		t.Fatalf("register mfg failed: %v", err)
	}
	if err := cc.RegisterOrganisation(newCtx(stub, "Org2MSP", "tx-2"), "ORG-DIST", "Global Dist", "DISTRIBUTOR", "Org2MSP"); err != nil {
		t.Fatalf("register dist failed: %v", err)
	}
	// MSP mismatch must fail.
	if err := cc.RegisterOrganisation(newCtx(stub, "Org1MSP", "tx-3"), "ORG-FAKE", "Fake", "PHARMACY", "Org2MSP"); err == nil {
		t.Fatal("expected MSP mismatch error")
	}

	// Register active ML-DSA-65 key metadata.
	if err := cc.RegisterPQCKey(newCtx(stub, "Org1MSP", "tx-4"), "MFG-KEY-1", "ORG-MFG", "ML-DSA-65", "pqc://keys/MFG-KEY-1", "sha256:mfg1", 1); err != nil {
		t.Fatalf("register mfg key failed: %v", err)
	}
	if err := cc.RegisterPQCKey(newCtx(stub, "Org2MSP", "tx-5"), "DIST-KEY-1", "ORG-DIST", "ML-DSA-65", "pqc://keys/DIST-KEY-1", "sha256:dist1", 1); err != nil {
		t.Fatalf("register dist key failed: %v", err)
	}

	// Non-manufacturer cannot create a batch.
	if err := cc.CreateBatch(newCtx(stub, "Org2MSP", "tx-6"), "BATCH-BAD", "Paracetamol", "ORG-DIST", 100, "2026-12-01", "2028-12-01", "EVT-BAD", "DIST-KEY-1", "EVD-BAD", "hash"); err == nil {
		t.Fatal("expected non-manufacturer batch creation error")
	}

	// Manufacturer creates batch.
	if err := cc.CreateBatch(newCtx(stub, "Org1MSP", "tx-7"), "BATCH-1001", "Paracetamol", "ORG-MFG", 1000, "2026-12-01", "2028-12-01", "EVT-1", "MFG-KEY-1", "EVD-1", "hash1"); err != nil {
		t.Fatalf("create batch failed: %v", err)
	}

	// Duplicate event ID must fail.
	if err := cc.TransferBatch(newCtx(stub, "Org1MSP", "tx-8"), "BATCH-1001", "EVT-1", "ORG-MFG", "ORG-DIST", 1000, "MFG-KEY-1", "EVD-2", "hash2"); err == nil {
		t.Fatal("expected duplicate event ID error")
	}

	// Non-owner cannot transfer batch.
	if err := cc.TransferBatch(newCtx(stub, "Org2MSP", "tx-9"), "BATCH-1001", "EVT-2", "ORG-DIST", "ORG-MFG", 1000, "DIST-KEY-1", "EVD-2", "hash2"); err == nil {
		t.Fatal("expected non-owner transfer error")
	}

	// Valid handoff from ORG-MFG to ORG-DIST.
	if err := cc.TransferBatch(newCtx(stub, "Org1MSP", "tx-10"), "BATCH-1001", "EVT-2", "ORG-MFG", "ORG-DIST", 1000, "MFG-KEY-1", "EVD-2", "hash2"); err != nil {
		t.Fatalf("transfer batch failed: %v", err)
	}

	// Wrong receiver cannot confirm receipt.
	if err := cc.ConfirmReceipt(newCtx(stub, "Org1MSP", "tx-11"), "BATCH-1001", "EVT-3", "ORG-MFG", "MFG-KEY-1", "EVD-3", "hash3"); err == nil {
		t.Fatal("expected wrong receiver error")
	}

	// Expected receiver confirms receipt.
	if err := cc.ConfirmReceipt(newCtx(stub, "Org2MSP", "tx-12"), "BATCH-1001", "EVT-3", "ORG-DIST", "DIST-KEY-1", "EVD-3", "hash3"); err != nil {
		t.Fatalf("confirm receipt failed: %v", err)
	}

	owned, err := cc.VerifyBatchOwnership(newCtx(stub, "Org2MSP", "tx-13"), "BATCH-1001", "ORG-DIST")
	if err != nil || !owned {
		t.Fatalf("expected ORG-DIST to own batch, owned=%v err=%v", owned, err)
	}

	history, err := cc.GetBatchHistory(newCtx(stub, "Org1MSP", "tx-14"), "BATCH-1001")
	if err != nil {
		t.Fatalf("get history failed: %v", err)
	}
	if len(history) != 3 {
		t.Fatalf("expected 3 history events, got %d", len(history))
	}

	// Register evidence metadata and commit a Merkle root.
	if err := cc.RegisterEvidence(newCtx(stub, "Org1MSP", "tx-15"), "EVD-1", "BATCH-1001", "EVT-1", "hash1", "minio://evd/1", "root-1", "ML-DSA-65", "MFG-KEY-1"); err != nil {
		t.Fatalf("register evidence failed: %v", err)
	}
	evd, err := cc.GetEvidenceMetadata(newCtx(stub, "Org2MSP", "tx-16"), "EVD-1")
	if err != nil || evd.ContentHash != "hash1" {
		t.Fatalf("unexpected evidence metadata: %+v err=%v", evd, err)
	}
	if err := cc.CommitMerkleRoot(newCtx(stub, "Org1MSP", "tx-17"), "root-1", 10); err != nil {
		t.Fatalf("commit merkle root failed: %v", err)
	}
	commitment, err := cc.GetMerkleCommitment(newCtx(stub, "Org2MSP", "tx-17b"), "root-1")
	if err != nil || commitment.MerkleRoot != "root-1" || commitment.BatchSize != 10 {
		t.Fatalf("unexpected merkle commitment: %+v err=%v", commitment, err)
	}
	if _, err := cc.GetMerkleCommitment(newCtx(stub, "Org2MSP", "tx-17c"), "missing-root"); err == nil {
		t.Fatal("expected missing merkle commitment error")
	}

	// Revoked key cannot be used for new transfers.
	if err := cc.RevokePQCKey(newCtx(stub, "Org2MSP", "tx-18"), "ORG-DIST", "DIST-KEY-1"); err != nil {
		t.Fatalf("revoke key failed: %v", err)
	}
	if err := cc.TransferBatch(newCtx(stub, "Org2MSP", "tx-19"), "BATCH-1001", "EVT-4", "ORG-DIST", "ORG-MFG", 1000, "DIST-KEY-1", "EVD-4", "hash4"); err == nil {
		t.Fatal("expected revoked key error")
	}
}

