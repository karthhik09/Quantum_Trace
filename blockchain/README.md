# Hyperledger Fabric Network (QuantumTrace)

Uses the official Hyperledger Fabric `test-network` (2 organisations: `Org1MSP` and `Org2MSP`) for local development.

## Disk Space Note

Official Fabric Docker images (peer, orderer, CA, tools) require several gigabytes of free disk space. Download and run them only when you have sufficient space or on a cloud VM / CI runner.

## Security Boundary

In this prototype, Fabric's native MSP identities and TLS channels use conventional cryptography (ECDSA/TLS). **ML-DSA-65 (NIST FIPS 204)** is used to authenticate application-level supply-chain event evidence via the isolated `pqc-service`.

## Setup

1. Clone `fabric-samples` and pull binaries/images (or set `FABRIC_SAMPLES_DIR` to an existing copy):

```bash
mkdir -p blockchain/network
cd blockchain/network
curl -sSLO https://raw.githubusercontent.com/hyperledger/fabric/main/scripts/install-fabric.sh
chmod +x install-fabric.sh
./install-fabric.sh --fabric-version 2.5.10 docker samples binary
```

2. Start the 2-org network, create channel `quantumtrace`, and deploy the Go chaincode:

```bash
chmod +x blockchain/scripts/*.sh
./blockchain/scripts/network-up.sh
```

3. Stop the network when finished:

```bash
./blockchain/scripts/network-down.sh
```

