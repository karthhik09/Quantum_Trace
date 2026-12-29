package com.quantumtrace.blockchain.controller;

import com.quantumtrace.blockchain.dto.MerkleAnchorBatchResponse;
import com.quantumtrace.blockchain.exception.FabricException;
import com.quantumtrace.blockchain.service.MerkleAnchoringService;
import com.quantumtrace.common.exception.GlobalExceptionHandler;
import com.quantumtrace.merkle.api.dto.MerkleCommitmentResponse;
import com.quantumtrace.merkle.domain.MerkleCommitmentStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MerkleAnchorController.class)
@Import(GlobalExceptionHandler.class)
class MerkleAnchorControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MerkleAnchoringService anchoringService;

    @Test
    void anchorPendingReturnsAnchoredAndFailedLists() throws Exception {
        MerkleCommitmentResponse anchored = new MerkleCommitmentResponse(
                "cid-1", "root-1", "SHA-256", "RFC6962-SHA256-V1", 3,
                MerkleCommitmentStatus.ANCHORED, "tx-1",
                Instant.parse("2026-12-29T06:00:00Z"),
                Instant.parse("2026-12-29T06:01:00Z"),
                List.of("evd-1")
        );
        when(anchoringService.anchorPendingCommitments()).thenReturn(new MerkleAnchorBatchResponse(
                List.of(anchored),
                List.of(new MerkleAnchorBatchResponse.AnchorFailure("root-2", "peer down"))
        ));

        mockMvc.perform(post("/api/merkle/anchor"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.anchored[0].merkleRoot").value("root-1"))
                .andExpect(jsonPath("$.data.failed[0].merkleRoot").value("root-2"))
                .andExpect(jsonPath("$.data.failed[0].reason").value("peer down"));
    }

    @Test
    void anchorRootReturnsBadGatewayOnFabricException() throws Exception {
        when(anchoringService.anchorRoot("root-fail"))
                .thenThrow(new FabricException("Merkle root was not committed on Fabric: peer down"));

        mockMvc.perform(post("/api/merkle/root-fail/anchor"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.status").value(502))
                .andExpect(jsonPath("$.message").value("Merkle root was not committed on Fabric: peer down"));
    }
}

