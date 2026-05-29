package com.vigilantstream.infrastructure.adapters.out.database;

import com.vigilantstream.domain.model.LogEvent;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.ZonedDateTime;
import java.util.UUID;

@Entity
@Table(name = "events")
public class LogEventEntity {

    @Id
    private UUID id;

    @Column(nullable = false)
    private ZonedDateTime timestamp;

    @Column(name = "source_ip", nullable = false, length = 45)
    private String sourceIp;

    @Column(name = "event_type", nullable = false, length = 50)
    private String eventType;

    @Column(length = 100)
    private String username;

    @Column(name = "raw_message", nullable = false, columnDefinition = "TEXT")
    private String rawMessage;

    public LogEventEntity() {}

    public LogEventEntity(UUID id, ZonedDateTime timestamp, String sourceIp, String eventType, String username, String rawMessage) {
        this.id = id;
        this.timestamp = timestamp;
        this.sourceIp = sourceIp;
        this.eventType = eventType;
        this.username = username;
        this.rawMessage = rawMessage;
    }

    public static LogEventEntity fromDomain(LogEvent domain) {
        return new LogEventEntity(
            domain.id(),
            domain.timestamp(),
            domain.sourceIp(),
            domain.eventType(),
            domain.username(),
            domain.rawMessage()
        );
    }

    public LogEvent toDomain() {
        return new LogEvent(
            this.id,
            this.timestamp,
            this.sourceIp,
            this.eventType,
            this.username,
            this.rawMessage
        );
    }

    // Getters and Setters
    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public ZonedDateTime getTimestamp() { return timestamp; }
    public void setTimestamp(ZonedDateTime timestamp) { this.timestamp = timestamp; }

    public String getSourceIp() { return sourceIp; }
    public void setSourceIp(String sourceIp) { this.sourceIp = sourceIp; }

    public String getEventType() { return eventType; }
    public void setEventType(String eventType) { this.eventType = eventType; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getRawMessage() { return rawMessage; }
    public void setRawMessage(String rawMessage) { this.rawMessage = rawMessage; }
}
