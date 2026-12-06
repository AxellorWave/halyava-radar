package org.halyavaradar.core.polling;

public class PollingAlreadyRunningException extends RuntimeException {
    public PollingAlreadyRunningException(String message) {
        super(message);
    }
}
