package com.quantumtrace.backend.exception;

import com.quantumtrace.backend.common.ErrorResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void handlesResourceNotFound() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/organisations/ORG-999");

        ResponseEntity<ErrorResponse> response = handler.handleNotFound(
                new ResourceNotFoundException("Organisation not found"),
                request
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().success()).isFalse();
        assertThat(response.getBody().error()).isEqualTo("NOT_FOUND");
        assertThat(response.getBody().path()).isEqualTo("/api/organisations/ORG-999");
    }

    @Test
    void handlesConflict() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/organisations");

        ResponseEntity<ErrorResponse> response = handler.handleConflict(
                new ConflictException("Organisation already exists"),
                request
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().error()).isEqualTo("CONFLICT");
    }
}

