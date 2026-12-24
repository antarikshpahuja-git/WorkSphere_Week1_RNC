package com.worksphere.model;

import java.time.Instant;
import java.util.Map;

/**
 * Consistent JSON error body returned for 4xx/5xx API responses.
 */
public record ApiError(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        Map<String, String> fieldErrors
) {
}
