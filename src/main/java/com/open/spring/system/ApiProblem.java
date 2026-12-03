package com.open.spring.system;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * A request the API refuses, with the status and a message for the user. Controllers that share the Flask backend's
 * contract answer it as {"message": "..."}, which is what the Pages sites show; see {@link #toResponse()}.
 */
public class ApiProblem extends RuntimeException {

    private final HttpStatus status;

    public ApiProblem(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public static ApiProblem badRequest(String message) {
        return new ApiProblem(HttpStatus.BAD_REQUEST, message);
    }

    public static ApiProblem forbidden(String message) {
        return new ApiProblem(HttpStatus.FORBIDDEN, message);
    }

    public static ApiProblem notFound(String message) {
        return new ApiProblem(HttpStatus.NOT_FOUND, message);
    }

    public HttpStatus getStatus() {
        return status;
    }

    public ResponseEntity<Map<String, String>> toResponse() {
        return ResponseEntity.status(status).body(Map.of("message", getMessage()));
    }
}
