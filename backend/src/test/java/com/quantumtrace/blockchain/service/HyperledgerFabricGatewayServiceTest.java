package com.quantumtrace.blockchain.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.quantumtrace.blockchain.dto.FabricTransactionResult;
import org.hyperledger.fabric.client.Contract;
import org.hyperledger.fabric.client.Proposal;
import org.hyperledger.fabric.client.Status;
import org.hyperledger.fabric.client.SubmittedTransaction;
import org.hyperledger.fabric.client.Transaction;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HyperledgerFabricGatewayServiceTest {

    @Test
    void forwardsKeyIdAndArgumentsInOrderForCreateBatch() throws Exception {
        Contract contract = mock(Contract.class);
        Proposal.Builder builder = mock(Proposal.Builder.class);
        Proposal proposal = mock(Proposal.class);
        Transaction endorsed = mock(Transaction.class);
        SubmittedTransaction submitted = mock(SubmittedTransaction.class);
        Status status = mock(Status.class);

        when(contract.newProposal("CreateBatch")).thenReturn(builder);
        when(builder.addArguments(any(String[].class))).thenReturn(builder);
        when(builder.build()).thenReturn(proposal);
        when(proposal.endorse()).thenReturn(endorsed);
        when(endorsed.submitAsync()).thenReturn(submitted);
        when(submitted.getStatus()).thenReturn(status);
        when(status.isSuccessful()).thenReturn(true);
        when(status.getTransactionId()).thenReturn("tx-create-1");

        HyperledgerFabricGatewayService service = new HyperledgerFabricGatewayService(contract, new ObjectMapper());
        FabricTransactionResult result = service.createBatch(
                "BATCH-1", "Paracetamol", "ORG-MFG-01", 1000,
                LocalDate.of(2026, 12, 1), LocalDate.of(2028, 12, 1),
                "EVT-1", "ORG-MFG-01-KEY-02", "EVD-1", "hash-1"
        );

        assertThat(result.committed()).isTrue();
        assertThat(result.transactionId()).isEqualTo("tx-create-1");
        verify(builder).addArguments(
                "BATCH-1", "Paracetamol", "ORG-MFG-01", "1000",
                "2026-12-01", "2028-12-01", "EVT-1", "ORG-MFG-01-KEY-02", "EVD-1", "hash-1"
        );
    }

    @Test
    void forwardsArgsForCommitMerkleRoot() throws Exception {
        Contract contract = mock(Contract.class);
        Proposal.Builder builder = mock(Proposal.Builder.class);
        Proposal proposal = mock(Proposal.class);
        Transaction endorsed = mock(Transaction.class);
        SubmittedTransaction submitted = mock(SubmittedTransaction.class);
        Status status = mock(Status.class);

        when(contract.newProposal("CommitMerkleRoot")).thenReturn(builder);
        when(builder.addArguments(any(String[].class))).thenReturn(builder);
        when(builder.build()).thenReturn(proposal);
        when(proposal.endorse()).thenReturn(endorsed);
        when(endorsed.submitAsync()).thenReturn(submitted);
        when(submitted.getStatus()).thenReturn(status);
        when(status.isSuccessful()).thenReturn(true);
        when(status.getTransactionId()).thenReturn("tx-merkle-1");

        HyperledgerFabricGatewayService service = new HyperledgerFabricGatewayService(contract, new ObjectMapper());
        FabricTransactionResult result = service.commitMerkleRoot("root-xyz", 3);

        assertThat(result.committed()).isTrue();
        verify(builder).addArguments("root-xyz", "3");
    }
}

