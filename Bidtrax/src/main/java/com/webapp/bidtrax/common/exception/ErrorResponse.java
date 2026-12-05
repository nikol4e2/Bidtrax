package com.webapp.bidtrax.common.exception;

import java.time.Instant;
import java.util.Map;

public record ErrorResponse (
    Instant timestamp,
    int status,
    String error,
    String message,
    Map<String, String> validationErrors
){
    public ErrorResponse(Instant timestamp, int status, String error, String message) {
        this(timestamp, status, error, message, null);
    }
}
