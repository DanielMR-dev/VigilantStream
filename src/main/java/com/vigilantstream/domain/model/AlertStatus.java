package com.vigilantstream.domain.model;

/**
 * Represents the lifecycle status of a security alert.
 * Pure domain enum — no framework dependencies.
 */
public enum AlertStatus {
    OPEN, INVESTIGATING, CLOSED
}
