package com.lending.bff.gateway;

/** The downstream did not answer: timedOut = no response in time, otherwise unreachable. */
public class DownstreamException extends RuntimeException {

    private final boolean timedOut;

    public DownstreamException(String message, boolean timedOut) {
        super(message);
        this.timedOut = timedOut;
    }

    public boolean isTimedOut() {
        return timedOut;
    }
}
