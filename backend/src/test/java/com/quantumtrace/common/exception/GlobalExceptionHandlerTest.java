package com.quantumtrace.common.exception;

import com.quantumtrace.common.api.ApiErrorResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void handlesResourceNotFoundException() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/evidence/123");

        ResponseEntity<ApiErrorResponse> response = handler.handleNotFound(
                new ResourceNotFoundException("Evidence not found"), request
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(404);
        assertThat(response.getBody().message()).isEqualTo("Evidence not found");
        assertThat(response.getBody().path()).isEqualTo("/api/evidence/123");
    }

    @Test
    void handlesConflictException() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/evidence");

        ResponseEntity<ApiErrorResponse> response = handler.handleConflict(
                new ConflictException("Duplicate evidence with conflicting hash"), request
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(409);
    }

    @Test
    void handlesStorageException() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/evidence");

        ResponseEntity<ApiErrorResponse> response = handler.handleStorageError(
                new StorageException("MinIO unreachable"), request
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(502);
        assertThat(response.getBody().message()).isEqualTo("MinIO unreachable");
    }
}
