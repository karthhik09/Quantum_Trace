package com.quantumtrace.blockchain.service;

import com.quantumtrace.blockchain.dto.FabricTransactionResult;
import com.quantumtrace.blockchain.dto.MerkleAnchorBatchResponse;
import com.quantumtrace.blockchain.exception.FabricException;
import com.quantumtrace.common.exception.ResourceNotFoundException;
import com.quantumtrace.merkle.api.dto.MerkleCommitmentResponse;
import com.quantumtrace.merkle.domain.MerkleCommitment;
import com.quantumtrace.merkle.domain.MerkleCommitmentStatus;
import com.quantumtrace.merkle.domain.MerkleLeaf;
import com.quantumtrace.merkle.repository.MerkleCommitmentRepository;
import com.quantumtrace.merkle.repository.MerkleLeafRepository;
import com.quantumtrace.merkle.service.MerkleService;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MerkleAnchoringServiceTest {

    private MerkleCommitment pendingEntity(String root, int leafCount) {
        return new MerkleCommitment(
                "cid-" + root,
                root,
                "SHA-256",
                "RFC6962-SHA256-V1",
                leafCount,
                MerkleCommitmentStatus.COMMITTED,
                Instant.parse("2026-12-29T06:00:00Z")
        );
    }

    private MerkleCommitmentResponse pendingResponse(String root, int leafCount) {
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

    private MerkleCommitmentResponse anchoredResponse(String root, int leafCount, String txId) {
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
    void batchReportsAnchoredAndFailedRoots() {
        MerkleService merkleService = mock(MerkleService.class);
        MerkleCommitmentRepository commitmentRepo = mock(MerkleCommitmentRepository.class);
        MerkleLeafRepository leafRepo = mock(MerkleLeafRepository.class);
        FabricGatewayService fabricService = mock(FabricGatewayService.class);

        when(merkleService.getPendingCommitments()).thenReturn(List.of(
                pendingResponse("root-1", 3),
                pendingResponse("root-2", 5)
        ));
        when(fabricService.commitMerkleRoot("root-1", 3))
                .thenReturn(new FabricTransactionResult(null, false, "endorsement failed"));
        when(fabricService.commitMerkleRoot("root-2", 5))
                .thenReturn(new FabricTransactionResult("tx-2", true, "COMMITTED"));
        when(merkleService.markAnchored("root-2", "tx-2"))
                .thenReturn(anchoredResponse("root-2", 5, "tx-2"));

        MerkleAnchoringService service = new MerkleAnchoringService(merkleService, commitmentRepo, leafRepo, fabricService);
        MerkleAnchorBatchResponse result = service.anchorPendingCommitments();

        assertThat(result.anchored()).hasSize(1);
        assertThat(result.anchored().get(0).merkleRoot()).isEqualTo("root-2");
        assertThat(result.failed()).hasSize(1);
        assertThat(result.failed().get(0).merkleRoot()).isEqualTo("root-1");
        assertThat(result.failed().get(0).reason()).contains("endorsement failed");
        verify(merkleService, never()).markAnchored("root-1", null);
    }

    @Test
    void anchorRootReturnsIdempotentlyWhenAlreadyAnchored() {
        MerkleService merkleService = mock(MerkleService.class);
        MerkleCommitmentRepository commitmentRepo = mock(MerkleCommitmentRepository.class);
        MerkleLeafRepository leafRepo = mock(MerkleLeafRepository.class);
        FabricGatewayService fabricService = mock(FabricGatewayService.class);

        MerkleCommitment entity = pendingEntity("root-done", 3);
        entity.markAnchored("tx-existing", Instant.parse("2026-12-29T06:05:00Z"));
        when(commitmentRepo.findByMerkleRoot("root-done")).thenReturn(Optional.of(entity));
        when(leafRepo.findByCommitmentIdOrderByLeafIndexAsc("cid-root-done"))
                .thenReturn(List.of(new MerkleLeaf("leaf-1", "cid-root-done", "evd-1", 0, "sha", "leafsha")));

        MerkleAnchoringService service = new MerkleAnchoringService(merkleService, commitmentRepo, leafRepo, fabricService);
        MerkleCommitmentResponse result = service.anchorRoot("root-done");

        assertThat(result.status()).isEqualTo(MerkleCommitmentStatus.ANCHORED);
        assertThat(result.blockchainTxId()).isEqualTo("tx-existing");
        verify(fabricService, never()).commitMerkleRoot(anyString(), anyInt());
    }

    @Test
    void anchorRootReconcilesAlreadyCommittedRootOnFabric() {
        MerkleService merkleService = mock(MerkleService.class);
        MerkleCommitmentRepository commitmentRepo = mock(MerkleCommitmentRepository.class);
        MerkleLeafRepository leafRepo = mock(MerkleLeafRepository.class);
        FabricGatewayService fabricService = mock(FabricGatewayService.class);

        when(commitmentRepo.findByMerkleRoot("root-retry")).thenReturn(Optional.of(pendingEntity("root-retry", 3)));
        when(fabricService.commitMerkleRoot("root-retry", 3))
                .thenReturn(new FabricTransactionResult(null, false, "merkle root already committed: root-retry"));
        when(fabricService.findMerkleCommitmentTxId("root-retry")).thenReturn("tx-recovered");
        when(merkleService.markAnchored("root-retry", "tx-recovered"))
                .thenReturn(anchoredResponse("root-retry", 3, "tx-recovered"));

        MerkleAnchoringService service = new MerkleAnchoringService(merkleService, commitmentRepo, leafRepo, fabricService);
        MerkleCommitmentResponse result = service.anchorRoot("root-retry");

        assertThat(result.blockchainTxId()).isEqualTo("tx-recovered");
        verify(merkleService).markAnchored("root-retry", "tx-recovered");
    }

    @Test
    void anchorRootThrowsNotFoundWhenMissing() {
        MerkleService merkleService = mock(MerkleService.class);
        MerkleCommitmentRepository commitmentRepo = mock(MerkleCommitmentRepository.class);
        MerkleLeafRepository leafRepo = mock(MerkleLeafRepository.class);
        FabricGatewayService fabricService = mock(FabricGatewayService.class);
        when(commitmentRepo.findByMerkleRoot("missing-root")).thenReturn(Optional.empty());

        MerkleAnchoringService service = new MerkleAnchoringService(merkleService, commitmentRepo, leafRepo, fabricService);

        assertThatThrownBy(() -> service.anchorRoot("missing-root"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void anchorRootThrowsFabricExceptionWhenCommitFails() {
        MerkleService merkleService = mock(MerkleService.class);
        MerkleCommitmentRepository commitmentRepo = mock(MerkleCommitmentRepository.class);
        MerkleLeafRepository leafRepo = mock(MerkleLeafRepository.class);
        FabricGatewayService fabricService = mock(FabricGatewayService.class);
        when(commitmentRepo.findByMerkleRoot("root-1")).thenReturn(Optional.of(pendingEntity("root-1", 3)));
        when(fabricService.commitMerkleRoot("root-1", 3))
                .thenReturn(new FabricTransactionResult(null, false, "peer down"));

        MerkleAnchoringService service = new MerkleAnchoringService(merkleService, commitmentRepo, leafRepo, fabricService);

        assertThatThrownBy(() -> service.anchorRoot("root-1"))
                .isInstanceOf(FabricException.class)
                .hasMessageContaining("peer down");
        verify(merkleService, never()).markAnchored(anyString(), anyString());
    }
}
