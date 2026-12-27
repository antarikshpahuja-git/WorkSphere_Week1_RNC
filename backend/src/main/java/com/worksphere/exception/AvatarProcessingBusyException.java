package com.worksphere.exception;

/**
 * Thrown when bounded in-memory avatar decoding reaches its concurrency ceiling.
 * Mapped to HTTP 503 Service Unavailable with a Retry-After header.
 */
public class AvatarProcessingBusyException extends RuntimeException {

    public AvatarProcessingBusyException(String message) {
        super(message);
    }
}
