#!/usr/bin/env bash
set -euo pipefail

# Starts the official Hyperledger Fabric test-network (2 orgs) and deploys
# the QuantumTrace Go chaincode. Requires fabric-samples to be present.
#
# Set FABRIC_SAMPLES_DIR if fabric-samples is located elsewhere.

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"
FABRIC_SAMPLES_DIR="${FABRIC_SAMPLES_DIR:-${REPO_ROOT}/blockchain/network/fabric-samples}"
TEST_NETWORK_DIR="${FABRIC_SAMPLES_DIR}/test-network"
CHANNEL_NAME="${CHANNEL_NAME:-quantumtrace}"
CC_NAME="${CC_NAME:-quantumtrace}"
CC_PATH="${REPO_ROOT}/chaincode"

if [ ! -d "${TEST_NETWORK_DIR}" ]; then
  echo "fabric-samples/test-network not found at: ${TEST_NETWORK_DIR}"
  echo "See blockchain/README.md for setup instructions (note disk space requirement)."
  exit 1
fi

cd "${TEST_NETWORK_DIR}"
./network.sh up createChannel -c "${CHANNEL_NAME}" -ca
./network.sh deployCC \
  -c "${CHANNEL_NAME}" \
  -ccn "${CC_NAME}" \
  -ccp "${CC_PATH}" \
  -ccl go

echo "Fabric network up on channel '${CHANNEL_NAME}' with chaincode '${CC_NAME}'."

