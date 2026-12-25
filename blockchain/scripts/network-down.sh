#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"
FABRIC_SAMPLES_DIR="${FABRIC_SAMPLES_DIR:-${REPO_ROOT}/blockchain/network/fabric-samples}"
TEST_NETWORK_DIR="${FABRIC_SAMPLES_DIR}/test-network"

if [ ! -d "${TEST_NETWORK_DIR}" ]; then
  echo "fabric-samples/test-network not found at: ${TEST_NETWORK_DIR}"
  exit 1
fi

cd "${TEST_NETWORK_DIR}"
./network.sh down
echo "Fabric network stopped and cleaned up."

