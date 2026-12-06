package org.halyavaradar.core.polling;

public class InvalidPollingRequestException extends RuntimeException {
    public InvalidPollingRequestException(String message) {
        super(message);
    }
}
