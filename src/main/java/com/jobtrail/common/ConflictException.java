package com.jobtrail.common;

/** Becomes HTTP 409. existingId is set when the conflict is a duplicate application. */
public class ConflictException extends RuntimeException {

    private final Long existingId;

    public ConflictException(String message) {
        this(message, null);
    }

    public ConflictException(String message, Long existingId) {
        super(message);
        this.existingId = existingId;
    }

    public Long getExistingId() {
        return existingId;
    }
}
