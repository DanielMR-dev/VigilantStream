package com.vigilantstream.domain.model;

/**
 * Represents the type of a log event ingested by the SIEM.
 * Pure domain enum — no framework dependencies.
 *
 * <p>The {@link #fromString(String)} factory method provides safe, case-insensitive
 * parsing with a fallback to {@link #UNKNOWN} for any unrecognized value.</p>
 */
public enum LogEventType {
    SSH_AUTH_FAIL, SQL_INJECTION, MALICIOUS, AUTH, WEB, UNKNOWN;

    /**
     * Parses a raw string into a {@code LogEventType}, applying trim and case-insensitive matching.
     *
     * @param value the raw event type string (may be null or blank)
     * @return the matching {@code LogEventType}, or {@link #UNKNOWN} if unrecognized, null, or blank
     */
    public static LogEventType fromString(String value) {
        if (value == null || value.trim().isBlank()) return UNKNOWN;
        try {
            return valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return UNKNOWN;
        }
    }
}
