# Hyperledger Fabric Network (QuantumTrace)

Uses the official Hyperledger Fabric `test-network` (2 organisations: `Org1MSP` and `Org2MSP`) for local development.

## Disk Space Note

Official Fabric Docker images (peer, orderer, CA, tools) require several gigabytes of free disk space. Run them in GitHub Codespaces or on a machine/VM with enough free disk space.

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

2. Start the 2-org network, create channel `quantumtrace`, and deploy the Go chaincode (uses CCaaS by default, which works on Docker 29+):

```bash
chmod +x blockchain/scripts/*.sh
./blockchain/scripts/network-up.sh
```

For classic lifecycle deployment on older Docker engines:

```bash
DEPLOY_MODE=classic ./blockchain/scripts/network-up.sh
```

3. Stop the network when finished:

```bash
./blockchain/scripts/network-down.sh
```

## Windows (Git Bash) Notes

- Install `jq` (required by Fabric's `test-network` scripts).
- Install `go` locally, or vendor dependencies using Docker (`golang:1.22-alpine`) before running classic `deployCC`.
- On Windows Git Bash, keep `MSYS_NO_PATHCONV` unset (setting it globally breaks `fabric-ca-client` / `configtxgen`); only `/var/run/docker.sock` needs Unix path handling.
