package com.quantumtrace.backend.organisation.controller;

import com.quantumtrace.backend.common.ApiResponse;
import com.quantumtrace.backend.organisation.dto.CreateOrganisationRequest;
import com.quantumtrace.backend.organisation.dto.OrganisationResponse;
import com.quantumtrace.backend.organisation.dto.PqcKeyResponse;
import com.quantumtrace.backend.organisation.dto.RegisterPqcKeyRequest;
import com.quantumtrace.backend.organisation.service.OrganisationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/organisations")
@RequiredArgsConstructor
@Tag(name = "Organisations", description = "Organisation registration and PQC public-key metadata")
public class OrganisationController {

    private final OrganisationService organisationService;

    @PostMapping
    @Operation(summary = "Register a new organisation")
    public ResponseEntity<ApiResponse<OrganisationResponse>> register(
            @Valid @RequestBody CreateOrganisationRequest request
    ) {
        OrganisationResponse created = organisationService.registerOrganisation(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Organisation registered", created));
    }

    @GetMapping
    @Operation(summary = "List registered organisations")
    public ResponseEntity<ApiResponse<List<OrganisationResponse>>> list() {
        return ResponseEntity.ok(ApiResponse.ok(organisationService.listOrganisations()));
    }

    @GetMapping("/{organisationId}")
    @Operation(summary = "Get organisation by ID")
    public ResponseEntity<ApiResponse<OrganisationResponse>> get(@PathVariable String organisationId) {
        return ResponseEntity.ok(ApiResponse.ok(organisationService.getOrganisation(organisationId)));
    }

    @PostMapping("/{organisationId}/keys")
    @Operation(summary = "Register PQC public-key metadata for an organisation")
    public ResponseEntity<ApiResponse<PqcKeyResponse>> registerKey(
            @PathVariable String organisationId,
            @Valid @RequestBody RegisterPqcKeyRequest request
    ) {
        PqcKeyResponse created = organisationService.registerKey(organisationId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("PQC key registered", created));
    }

    @GetMapping("/{organisationId}/keys")
    @Operation(summary = "List PQC keys for an organisation")
    public ResponseEntity<ApiResponse<List<PqcKeyResponse>>> listKeys(@PathVariable String organisationId) {
        return ResponseEntity.ok(ApiResponse.ok(organisationService.listKeys(organisationId)));
    }

    @PostMapping("/{organisationId}/keys/{keyId}/revoke")
    @Operation(summary = "Revoke a PQC key (historical signatures remain verifiable)")
    public ResponseEntity<ApiResponse<PqcKeyResponse>> revokeKey(
            @PathVariable String organisationId,
            @PathVariable String keyId
    ) {
        return ResponseEntity.ok(ApiResponse.ok("PQC key revoked", organisationService.revokeKey(organisationId, keyId)));
    }
}

