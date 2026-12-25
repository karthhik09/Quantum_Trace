package main

import (
	"log"

	"github.com/hyperledger/fabric-contract-api-go/v2/contractapi"
)

func main() {
	cc, err := contractapi.NewChaincode(&QuantumTraceContract{})
	if err != nil {
		log.Panicf("failed to create quantumtrace chaincode: %v", err)
	}
	if err := cc.Start(); err != nil {
		log.Panicf("failed to start quantumtrace chaincode: %v", err)
	}
}

