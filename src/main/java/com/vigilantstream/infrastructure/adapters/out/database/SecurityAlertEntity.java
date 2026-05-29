package com.vigilantstream.infrastructure.adapters.out.database;

import com.vigilantstream.domain.model.AlertStatus;
import com.vigilantstream.domain.model.LogSeverity;
import com.vigilantstream.domain.model.SecurityAlert;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.ZonedDateTime;
import java.util.UUID;

/**
 * JPA entity for persisting {@link SecurityAlert} domain objects.
 * Maps domain enums {@link LogSeverity} and {@link AlertStatus} to/from plain String columns.
 */
@Entity
@Table(name = "alerts")
public class SecurityAlertEntity {

    @Id
    private UUID id;

    @Column(name = "rule_name", nullable = false, length = 100)
    private String ruleName;

    @Column(nullable = false, length = 20)
    private String severity;

    @Column(name = "target_ip", nullable = false, length = 45)
    private String targetIp;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "created_at", nullable = false)
    private ZonedDateTime createdAt;

    @Column(nullable = false, length = 20)
    private String status;

    public SecurityAlertEntity() {}

    public SecurityAlertEntity(UUID id, String ruleName, String severity, String targetIp, String description, ZonedDateTime createdAt, String status) {
        this.id = id;
        this.ruleName = ruleName;
        this.severity = severity;
        this.targetIp = targetIp;
        this.description = description;
        this.createdAt = createdAt;
        this.status = status;
    }

    /**
     * Converts a domain {@link SecurityAlert} into a JPA entity.
     * Enums are serialized via {@code .name()}.
     */
    public static SecurityAlertEntity fromDomain(SecurityAlert alert) {
        return new SecurityAlertEntity(
            alert.id(),
            alert.ruleName(),
            alert.severity().name(),
            alert.targetIp(),
            alert.description(),
            alert.createdAt(),
            alert.status().name()
        );
    }

    /**
     * Converts this JPA entity back into a domain {@link SecurityAlert}.
     * String columns are deserialized via {@code valueOf()}.
     */
    public SecurityAlert toDomain() {
        return new SecurityAlert(
            this.id,
            this.ruleName,
            LogSeverity.valueOf(this.severity),
            this.targetIp,
            this.description,
            this.createdAt,
            AlertStatus.valueOf(this.status)
        );
    }

    // Getters and Setters
    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public String getRuleName() { return ruleName; }
    public void setRuleName(String ruleName) { this.ruleName = ruleName; }

    public String getSeverity() { return severity; }
    public void setSeverity(String severity) { this.severity = severity; }

    public String getTargetIp() { return targetIp; }
    public void setTargetIp(String targetIp) { this.targetIp = targetIp; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public ZonedDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(ZonedDateTime createdAt) { this.createdAt = createdAt; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
