package com.vigilantstream.infrastructure.adapters.out.database;

import com.vigilantstream.domain.model.AlertStatus;
import com.vigilantstream.domain.model.LogSeverity;
import com.vigilantstream.domain.model.SecurityAlert;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "security_alerts")
public class SecurityAlertEntity {

    @Id
    private UUID id;

    @Column(name = "log_event_id", nullable = false)
    private UUID logEventId;

    @Column(nullable = false)
    private Instant timestamp;

    @Column(name = "rule_id", nullable = false)
    private String ruleId;

    @Column(name = "rule_name", nullable = false)
    private String ruleName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LogSeverity severity;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AlertStatus status;

    public SecurityAlertEntity() {}

    public SecurityAlertEntity(UUID id, UUID logEventId, Instant timestamp, String ruleId, String ruleName, LogSeverity severity, String description, AlertStatus status) {
        this.id = id;
        this.logEventId = logEventId;
        this.timestamp = timestamp;
        this.ruleId = ruleId;
        this.ruleName = ruleName;
        this.severity = severity;
        this.description = description;
        this.status = status;
    }

    public static SecurityAlertEntity fromDomain(SecurityAlert alert) {
        return new SecurityAlertEntity(
            alert.id(),
            alert.logEventId(),
            alert.timestamp(),
            alert.ruleId(),
            alert.ruleName(),
            alert.severity(),
            alert.description(),
            alert.status()
        );
    }

    public SecurityAlert toDomain() {
        return new SecurityAlert(
            this.id,
            this.logEventId,
            this.timestamp,
            this.ruleId,
            this.ruleName,
            this.severity,
            this.description,
            this.status
        );
    }

    // Getters and Setters (Standard JPA requirement)
    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getLogEventId() { return logEventId; }
    public void setLogEventId(UUID logEventId) { this.logEventId = logEventId; }
    public Instant getTimestamp() { return timestamp; }
    public void setTimestamp(Instant timestamp) { this.timestamp = timestamp; }
    public String getRuleId() { return ruleId; }
    public void setRuleId(String ruleId) { this.ruleId = ruleId; }
    public String getRuleName() { return ruleName; }
    public void setRuleName(String ruleName) { this.ruleName = ruleName; }
    public LogSeverity getSeverity() { return severity; }
    public void setSeverity(LogSeverity severity) { this.severity = severity; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public AlertStatus getStatus() { return status; }
    public void setStatus(AlertStatus status) { this.status = status; }
}
