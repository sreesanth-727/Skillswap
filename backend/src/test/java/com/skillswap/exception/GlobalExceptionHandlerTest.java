package com.skillswap.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.skillswap.dto.ApiErrorResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void mapsApiExceptionToExpectedStatus() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/register");
        ResponseEntity<ApiErrorResponse> response = handler.handleApiException(
            ApiException.conflict("Email already registered"),
            request
        );

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(409, response.getBody().status());
        assertEquals("Email already registered", response.getBody().message());
        assertEquals("/api/auth/register", response.getBody().path());
    }

    @Test
    void unexpectedExceptionDoesNotLeakInternalMessage() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/profile/me");
        ResponseEntity<ApiErrorResponse> response = handler.handleUnexpected(
            new RuntimeException("Sensitive internal SQL details"),
            request
        );

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("An unexpected error occurred", response.getBody().message());
    }
}
