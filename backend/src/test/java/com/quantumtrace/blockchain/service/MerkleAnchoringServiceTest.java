package com.quantumtrace.blockchain.service;

import com.quantumtrace.blockchain.dto.FabricTransactionResult;
import com.quantumtrace.common.exception.ResourceNotFoundException;
import com.quantumtrace.merkle.api.dto.MerkleCommitmentResponse;
import com.quantumtrace.merkle.domain.MerkleCommitmentStatus;
import com.quantumtrace.merkle.service.MerkleService;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MerkleAnchoringServiceTest {

    private MerkleCommitmentResponse pendingCommitment(String root, int leafCount) {
        return new MerkleCommitmentResponse(
                "cid-" + root,
                root,
                "SHA-256",
                "RFC6962-SHA256-V1",
                leafCount,
                MerkleCommitmentStatus.COMMITTED,
                null,
                Instant.parse("2026-12-29T06:00:00Z"),
                null,
                List.of("evd-1")
        );
    }

    private MerkleCommitmentResponse anchoredCommitment(String root, int leafCount, String txId) {
        return new MerkleCommitmentResponse(
                "cid-" + root,
                root,
                "SHA-256",
                "RFC6962-SHA256-V1",
                leafCount,
                MerkleCommitmentStatus.ANCHORED,
                txId,
                Instant.parse("2026-12-29T06:00:00Z"),
                Instant.parse("2026-12-29T06:01:00Z"),
                List.of("evd-1")
        );
    }

    @Test
    void anchorsCommittedRootsAndSkipsFailedOne() {
        MerkleService merkleService = mock(MerkleService.class);
        FabricGatewayService fabricService = mock(FabricGatewayService.class);

        when(merkleService.getPendingCommitments()).thenReturn(List.of(
                pendingCommitment("root-1", 3),
                pendingCommitment("root-2", 5)
        ));
        when(fabricService.commitMerkleRoot("root-1", 3))
                .thenReturn(new FabricTransactionResult(null, false, "endorsement failed"));
        when(fabricService.commitMerkleRoot("root-2", 5))
                .thenReturn(new FabricTransactionResult("tx-2", true, "COMMITTED"));
        when(merkleService.markAnchored("root-2", "tx-2"))
                .thenReturn(anchoredCommitment("root-2", 5, "tx-2"));

        MerkleAnchoringService service = new MerkleAnchoringService(merkleService, fabricService);
        List<MerkleCommitmentResponse> results = service.anchorPendingCommitments();

        assertThat(results).hasSize(1);
        assertThat(results.get(0).merkleRoot()).isEqualTo("root-2");
        assertThat(results.get(0).blockchainTxId()).isEqualTo("tx-2");
        verify(merkleService, never()).markAnchored("root-1", null);
        verify(merkleService).markAnchored("root-2", "tx-2");
    }

    @Test
    void anchorRootThrowsWhenNotPending() {
        MerkleService merkleService = mock(MerkleService.class);
        FabricGatewayService fabricService = mock(FabricGatewayService.class);
        when(merkleService.getPendingCommitments()).thenReturn(List.of());

        MerkleAnchoringService service = new MerkleAnchoringService(merkleService, fabricService);

        assertThatThrownBy(() -> service.anchorRoot("missing-root"))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(fabricService, never()).commitMerkleRoot(anyString(), anyInt());
    }

    @Test
    void anchorRootThrowsWhenFabricDoesNotCommit() {
        MerkleService merkleService = mock(MerkleService.class);
        FabricGatewayService fabricService = mock(FabricGatewayService.class);
        when(merkleService.getPendingCommitments()).thenReturn(List.of(pendingCommitment("root-1", 3)));
        when(fabricService.commitMerkleRoot("root-1", 3))
                .thenReturn(new FabricTransactionResult(null, false, "peer down"));

        MerkleAnchoringService service = new MerkleAnchoringService(merkleService, fabricService);

        assertThatThrownBy(() -> service.anchorRoot("root-1"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("peer down");
        verify(merkleService, never()).markAnchored(anyString(), anyString());
    }
}

