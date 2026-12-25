package com.quantumtrace.merkle.api;

import com.quantumtrace.common.exception.ConflictException;
import com.quantumtrace.common.exception.GlobalExceptionHandler;
import com.quantumtrace.common.exception.ResourceNotFoundException;
import com.quantumtrace.merkle.api.dto.MerkleCommitmentResponse;
import com.quantumtrace.merkle.api.dto.MerkleProofResponse;
import com.quantumtrace.merkle.domain.MerkleCommitmentStatus;
import com.quantumtrace.merkle.domain.MerkleProofStep;
import com.quantumtrace.merkle.domain.SiblingPosition;
import com.quantumtrace.merkle.service.MerkleService;
import com.quantumtrace.merkle.service.MerkleTreeBuilder;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MerkleController.class)
@Import(GlobalExceptionHandler.class)
class MerkleControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MerkleService merkleService;

    @Test
    void commitMerkleRootReturns201WithoutBody() throws Exception {
        MerkleCommitmentResponse response = new MerkleCommitmentResponse(
                "c-1", "a".repeat(64), "SHA-256", MerkleTreeBuilder.TREE_SCHEME,
                2, MerkleCommitmentStatus.COMMITTED, null, Instant.parse("2026-12-25T14:00:00Z"),
                null, List.of("ev-1", "ev-2")
        );
        when(merkleService.commitPendingEvidence(any())).thenReturn(response);

        mockMvc.perform(post("/api/merkle/commit"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.leafCount").value(2))
                .andExpect(jsonPath("$.data.merkleRoot").value("a".repeat(64)));
    }

    @Test
    void commitMerkleRootReturns409WhenNoEligibleEvidence() throws Exception {
        when(merkleService.commitPendingEvidence(any()))
                .thenThrow(new ConflictException("No eligible uncommitted evidence records found"));

        mockMvc.perform(post("/api/merkle/commit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"batchId\":\"batch-empty\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void getProofReturns200And404WhenMissing() throws Exception {
        String root = "b".repeat(64);
        MerkleProofResponse proof = new MerkleProofResponse(
                root, "ev-1", "c".repeat(64), "d".repeat(64), 0, 2,
                "SHA-256", MerkleTreeBuilder.TREE_SCHEME,
                List.of(new MerkleProofStep("e".repeat(64), SiblingPosition.RIGHT)),
                Instant.parse("2026-12-25T14:00:00Z")
        );
        when(merkleService.getProof(root, "ev-1")).thenReturn(proof);

        mockMvc.perform(get("/api/merkle/{root}/proof/{evidenceId}", root, "ev-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.leafIndex").value(0))
                .andExpect(jsonPath("$.data.proofSteps[0].position").value("RIGHT"));

        when(merkleService.getProof(root, "missing"))
                .thenThrow(new ResourceNotFoundException("Not found"));

        mockMvc.perform(get("/api/merkle/{root}/proof/{evidenceId}", root, "missing"))
                .andExpect(status().isNotFound());
    }
}
