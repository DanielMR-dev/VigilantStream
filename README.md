# VigilantStream - SIEM Core Engine

VigilantStream is a real-time log processing and correlation engine that serves as the central core of a corporate SIEM. It is built under **Hexagonal Architecture (Ports & Adapters)** and **Domain-Driven Design (DDD)** principles, maximizing immutability and highly efficient concurrency using **Java 21 (Virtual Threads - Project Loom)**.

---

## 1. Architectural Structure & Package Layout

The project maintains a strict separation of concerns, ensuring that the core security rules (correlation engine) do not depend on external frameworks, databases, or message brokers (Kafka/PostgreSQL).

```text
com.vigilantstream
│
├── domain/                               # Core Domain Layer (Pure Business Rules)
│   ├── model/                            # Immutable Models (Records) & Enums
│   │   ├── LogEvent.java                 # Normalized Log contract
│   │   ├── SecurityAlert.java            # Correlated Security Alert contract
│   │   ├── LogSeverity.java              # LOW, MEDIUM, HIGH, CRITICAL
│   │   ├── AlertStatus.java              # OPEN, INVESTIGATING, CLOSED
│   │   ├── LogEventType.java             # SSH_AUTH_FAIL, SQL_INJECTION, MALICIOUS, AUTH, WEB, UNKNOWN
│   │   └── LogParsingException.java      # Domain exception for parsing failures
│   ├── service/                          # Pure Domain Services
│   │   └── CorrelationEngine.java        # Security Rules Correlation Engine (atomic cooldowns)
│   └── ports/                            # Boundaries and SPIs of the Domain
│       ├── in/                           # Inbound Ports (Use Cases)
│       │   └── ProcessLogUseCase.java
│       └── out/                          # Outbound Ports (External SPIs)
│           ├── AlertRepositoryPort.java
│           ├── EventRepositoryPort.java
│           ├── EventPublisherPort.java
│           ├── NotificationPort.java
│           ├── DeadLetterPort.java        # DLQ for failed messages
│           └── LogParserPort.java         # Log parsing strategy
│
├── application/                          # Application Orchestration Layer
│   └── service/
│       └── ProcessLogService.java        # Two-phase: transactional (DB) + post-transactional (I/O)
│
└── infrastructure/                       # Infrastructure Adapters & Framework Config
    ├── config/                           # Bean declarations
    │   ├── AppConfig.java
    │   ├── KafkaConfig.java              # Virtual Threads + DefaultErrorHandler + ExponentialBackOff
    │   └── SecurityConfig.java           # Spring Security: HTTP Basic, CORS, CSRF
    ├── adapters/                         # Technology-specific Adapters
    │   ├── in/                           # Inbound Adapters
    │   │   ├── kafka/
    │   │   │   └── KafkaLogConsumerAdapter.java  # raw-logs consumer (JSON + regex parsing)
    │   │   └── rest/
    │   │       ├── AlertRestController.java       # REST API controller
    │   │       ├── ErrorResponse.java             # Standardized error DTO
    │   │       └── GlobalExceptionHandler.java    # Centralized exception handling
    │   └── out/                          # Outbound Adapters
    │       ├── database/                 # PostgreSQL JPA persistence
    │       │   ├── LogEventEntity.java
    │       │   ├── SecurityAlertEntity.java
    │       │   ├── JpaLogEventRepository.java
    │       │   ├── JpaSecurityAlertRepository.java
    │       │   ├── PostgresEventRepositoryAdapter.java
    │       │   └── PostgresAlertRepositoryAdapter.java
    │       ├── kafka/                    # Kafka publishers
    │       │   ├── KafkaEventPublisherAdapter.java   # security-alerts topic
    │       │   └── KafkaDeadLetterAdapter.java       # raw-logs-dlq topic
    │       ├── http/                     # Outgoing Webhook notification
    │       │   ├── CriticalAlertNotificationDTO.java
    │       │   └── WebhookNotificationAdapter.java
    │       └── parsing/                  # Log parsing strategies
    │           ├── JsonLogParserAdapter.java         # JSON format parser
    │           ├── RegexLogParserAdapter.java        # Regex format parser (fallback)
    │           └── CompositeLogParserAdapter.java    # JSON-first, regex-fallback
    └── VigilantStreamApplication.java    # Spring Boot entry point
```

---

## 2. Concurrency Strategy (Java 21 Virtual Threads)

In a highly concurrent SIEM engine, I/O-bound operations (database writes, publishing to messaging queues, outgoing webhook requests) are the typical bottle-necks.

VigilantStream mitigates this by delegating the execution of Kafka message processing to a **Virtual Thread Task Executor (Project Loom)** inside `KafkaConfig.java`:

- Every single log message consumed from `raw-logs` is handled within its own lightweight virtual thread.
- If a thread blocks (e.g. waiting for a PostgreSQL response or an external Webhook API request), the underlying operating system *Carrier Thread* is unmounted immediately to execute other virtual threads.
- This configuration scales log-ingestion capacities to millions of logs daily with minimal hardware resource usage and no reactive code overhead.

---

## 3. Security

VigilantStream enforces security at the API layer through Spring Security:

- **HTTP Basic authentication** on all endpoints under `/api/**`. Every request must include a valid `Authorization` header.
- **Credentials** are configured via environment variables `API_USERNAME` and `API_PASSWORD` (defaults: `admin` / `changeme`).
- **CORS** is restricted to origins specified in the `CORS_ALLOWED_ORIGINS` environment variable (comma-separated list). All origins are denied by default.
- **CSRF** is disabled — the API is stateless and does not use sessions or browser cookies.

Example authenticated request:
```bash
curl -u admin:changeme http://localhost:8080/api/v1/alerts/{id}
```

---

## 4. Resilience

The platform is designed for fault-tolerant log ingestion:

- **Dead Letter Queue (`raw-logs-dlq`)**: Messages that fail parsing (invalid JSON, unrecognized format) are forwarded to the DLQ topic instead of being discarded, allowing operators to inspect and replay them.
- **DefaultErrorHandler with ExponentialBackOff**: The Kafka listener container uses Spring Kafka's `DefaultErrorHandler` with an exponential backoff strategy for transient infrastructure errors (e.g., database connection drops). After the retry limit is exhausted, messages are sent to the DLQ.
- **Multi-format Parsing**: Incoming raw logs are parsed through `CompositeLogParserAdapter` which attempts JSON parsing first, falling back to regex-based parsing. This ensures compatibility with both structured and semi-structured log sources.

---

## 5. Prerequisites

- **Java Development Kit (JDK):** Version 21 or higher.
- **Maven:** Version 3.9 or higher.
- **Docker & Docker Compose:** To run local databases and messaging infrastructure (Kafka + PostgreSQL).

---

## 6. Local Execution Guide

### Step 1: Start PostgreSQL and Kafka
A `docker-compose.yml` file is provided in the project root. Spin up the services by running:

```bash
docker-compose up -d
```

This will run:
1. **PostgreSQL** on port `5432` with a database named `vigilantstream`.
2. **Apache Kafka (KRaft mode)** on port `9092` (no Zookeeper required).

### Step 2: Run the Spring Boot Application
Compile and run the application locally:

```bash
mvn spring-boot:run
```

The application will read `src/main/resources/application.yml`, automatically connect to the local database, and auto-initialize the SQL schema using JPA.

---

## 7. Pipeline Validation (Ingestion Test)

You can verify the end-to-end integration by manually injecting a log and querying the generated alert.

### 1. Publish a Raw Log Event to Kafka
Send a test log event to the `raw-logs` topic using the Kafka console producer:

```bash
docker exec -it vigilant-stream-kafka kafka-console-producer \
  --bootstrap-server localhost:9092 \
  --topic raw-logs
```

**Example — JSON payload (parsed by JsonLogParserAdapter):**
```json
{"id": "d748f219-c0c1-4b13-8cfb-d9d15024227f", "source": "firewall-edge-01", "logType": "AUTH", "severity": "MEDIUM", "payload": {"failed_attempts": 6, "username": "admin"}}
```

**Example — Regex payload (parsed by RegexLogParserAdapter as fallback):**
```text
2025-01-15T10:30:00Z sshd[1234]: Failed password for admin from 192.168.1.50 port 22 ssh2
```

Messages that are malformed (neither valid JSON nor matching the regex pattern) are automatically routed to the `raw-logs-dlq` Dead Letter Queue for manual inspection.

### 2. Verify Detection in the Database
The correlation engine evaluates this event and triggers the security rule `RULE-002: Brute Force Attempt Detected`, creating a `HIGH` severity alert.

Query the alert database record via the REST API endpoint (with HTTP Basic authentication):

```bash
curl -u admin:changeme http://localhost:8080/api/v1/alerts/d748f219-c0c1-4b13-8cfb-d9d15024227f
```

### 3. Critical Flow Webhook Trigger
If you push a log event with `severity` set to `CRITICAL` or with a `"malicious_activity": true` flag:
```json
{"source": "waf-web-01", "logType": "WEB", "severity": "CRITICAL", "payload": {"malicious_activity": true, "uri": "/etc/passwd"}}
```
The application will persist the alert, broadcast the security alert to the `security-alerts` Kafka topic, and dispatch an HTTP POST request to the webhook URL configured at `app.webhook.critical-alert-url` concurrently.

---

## 8. Environment Variables

The following environment variables override the default `application.yml` configuration:

| Variable                 | Default                              | Description                                       |
|--------------------------|--------------------------------------|---------------------------------------------------|
| `DATABASE_URL`           | `jdbc:postgresql://localhost:5432/vigilantstream` | PostgreSQL JDBC connection URL      |
| `DATABASE_USERNAME`      | `postgres`                           | Database username                                 |
| `DATABASE_PASSWORD`      | `postgres`                           | Database password                                 |
| `KAFKA_BOOTSTRAP_SERVERS`| `localhost:9092`                     | Kafka bootstrap servers (comma-separated)         |
| `WEBHOOK_CRITICAL_URL`   | *(none)*                             | HTTP endpoint for critical-alert webhook delivery |
| `API_USERNAME`           | `admin`                              | Username for HTTP Basic authentication            |
| `API_PASSWORD`           | `changeme`                           | Password for HTTP Basic authentication            |
| `CORS_ALLOWED_ORIGINS`   | *(none, all denied)*                 | Comma-separated list of allowed CORS origins      |
