package main

import (
	"log"
	"os"

	"github.com/hyperledger/fabric-chaincode-go/v2/shim"
	"github.com/hyperledger/fabric-contract-api-go/v2/contractapi"
)

func main() {
	cc, err := contractapi.NewChaincode(&QuantumTraceContract{})
	if err != nil {
		log.Panicf("failed to create quantumtrace chaincode: %v", err)
	}

	// Run as Chaincode-as-a-Service (CCaaS) when server address and CCID are provided.
	// This avoids Fabric 2.5's legacy go-dockerclient build step on Docker 29+.
	serverAddr := os.Getenv("CHAINCODE_SERVER_ADDRESS")
	ccid := os.Getenv("CORE_CHAINCODE_ID_NAME")
	if serverAddr != "" && ccid != "" {
		server := &shim.ChaincodeServer{
			CCID:    ccid,
			Address: serverAddr,
			CC:      cc,
			TLSProps: shim.TLSProperties{
				Disabled: true,
			},
		}
		log.Printf("starting quantumtrace chaincode server at %s", serverAddr)
		if err := server.Start(); err != nil {
			log.Panicf("failed to start quantumtrace chaincode server: %v", err)
		}
		return
	}

	if err := cc.Start(); err != nil {
		log.Panicf("failed to start quantumtrace chaincode: %v", err)
	}
}
