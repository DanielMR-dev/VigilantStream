package com.vigilantstream.domain.model;

/**
 * Domain exception thrown when a raw log message cannot be parsed into a {@link LogEvent}.
 * Extends {@link RuntimeException} so it can be used with {@code throw} statements.
 *
 * <p>The detail message (accessible via {@link #getMessage()}) contains the parsing reason.
 * Pure domain class — no framework dependencies.</p>
 */
public class LogParsingException extends RuntimeException {

    private final String rawMessage;

    /**
     * Constructs a new parsing exception.
     *
     * @param rawMessage the original raw log message that failed parsing (stored as a field)
     * @param reason     human-readable description of the parsing failure (becomes the exception's detail message)
     */
    public LogParsingException(String rawMessage, String reason) {
        super(reason);
        this.rawMessage = rawMessage;
    }

    /**
     * @return the original raw log message that could not be parsed
     */
    public String getRawMessage() {
        return rawMessage;
    }
}
