package com.quantumtrace.blockchain.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.quantumtrace.config.IntegrationStubsConfig;
import com.quantumtrace.verification.api.dto.VerificationStageResult;
import com.quantumtrace.verification.api.dto.VerificationStageStatus;
import com.quantumtrace.verification.port.BlockchainAnchorReader;
import com.quantumtrace.verification.port.VerificationPortsConfig;
import org.hyperledger.fabric.client.Contract;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FabricBlockchainAnchorReaderTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void returnsPassedWhenLedgerRootAndTxIdMatch() throws Exception {
        Contract contract = mock(Contract.class);
        String json = """
                {"merkleRoot":"root-abc","batchSize":3,"committedBy":"Org1MSP","txId":"tx-123","committedAt":"2026-12-29T06:00:00Z"}
                """;
        when(contract.evaluateTransaction("GetMerkleCommitment", "root-abc"))
                .thenReturn(json.getBytes(StandardCharsets.UTF_8));

        FabricBlockchainAnchorReader reader = new FabricBlockchainAnchorReader(contract, objectMapper);
        VerificationStageResult result = reader.verifyAnchoredRoot("root-abc", "tx-123");

        assertThat(result.status()).isEqualTo(VerificationStageStatus.PASSED);
        assertThat(result.detail()).contains("tx-123");
    }

    @Test
    void returnsFailedWhenTxIdDoesNotMatch() throws Exception {
        Contract contract = mock(Contract.class);
        String json = """
                {"merkleRoot":"root-abc","batchSize":3,"committedBy":"Org1MSP","txId":"tx-999","committedAt":"2026-12-29T06:00:00Z"}
                """;
        when(contract.evaluateTransaction("GetMerkleCommitment", "root-abc"))
                .thenReturn(json.getBytes(StandardCharsets.UTF_8));

        FabricBlockchainAnchorReader reader = new FabricBlockchainAnchorReader(contract, objectMapper);
        VerificationStageResult result = reader.verifyAnchoredRoot("root-abc", "tx-123");

        assertThat(result.status()).isEqualTo(VerificationStageStatus.FAILED);
    }

    @Test
    void returnsFailedWhenRootNotFoundOnLedger() throws Exception {
        Contract contract = mock(Contract.class);
        when(contract.evaluateTransaction("GetMerkleCommitment", "missing-root"))
                .thenThrow(new RuntimeException("merkle commitment not found: missing-root"));

        FabricBlockchainAnchorReader reader = new FabricBlockchainAnchorReader(contract, objectMapper);
        VerificationStageResult result = reader.verifyAnchoredRoot("missing-root", "tx-123");

        assertThat(result.status()).isEqualTo(VerificationStageStatus.FAILED);
    }

    @Test
    void returnsUnavailableWhenFabricThrowsTransportError() throws Exception {
        Contract contract = mock(Contract.class);
        when(contract.evaluateTransaction("GetMerkleCommitment", "root-abc"))
                .thenThrow(new RuntimeException("peer unreachable"));

        FabricBlockchainAnchorReader reader = new FabricBlockchainAnchorReader(contract, objectMapper);
        VerificationStageResult result = reader.verifyAnchoredRoot("root-abc", "tx-123");

        assertThat(result.status()).isEqualTo(VerificationStageStatus.UNAVAILABLE);
    }

    @Test
    void realFabricBeansOverrideStubsAndDefaultPorts() {
        Contract contract = mock(Contract.class);
        new ApplicationContextRunner()
                .withBean(Contract.class, () -> contract)
                .withBean(ObjectMapper.class, ObjectMapper::new)
                .withUserConfiguration(
                        HyperledgerFabricGatewayService.class,
                        FabricBlockchainAnchorReader.class,
                        IntegrationStubsConfig.class,
                        VerificationPortsConfig.class
                )
                .withPropertyValues(
                        "quantumtrace.fabric.enabled=true",
                        "quantumtrace.stubs.enabled=true"
                )
                .run(context -> {
                    assertThat(context.getBean(FabricGatewayService.class))
                            .isInstanceOf(HyperledgerFabricGatewayService.class);
                    assertThat(context.getBean(BlockchainAnchorReader.class))
                            .isInstanceOf(FabricBlockchainAnchorReader.class);
                });
    }
}

