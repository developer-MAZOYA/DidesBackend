package org.dides.studentmanagement.service;

public class ConfirmationAttemptException extends RuntimeException {
    private final boolean throttled;

    public ConfirmationAttemptException(boolean throttled) {
        super(throttled ? "Too many attempts. Try again in 15 minutes." : "Invalid confirmation code.");
        this.throttled = throttled;
    }

    public boolean isThrottled() {
        return throttled;
    }
}
