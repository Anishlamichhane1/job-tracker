package com.jobtrail.common;

/** Thrown when a row doesn't exist OR belongs to someone else. Both become 404. */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
