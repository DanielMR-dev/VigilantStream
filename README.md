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
│   │   ├── LogSeverity.java
│   │   └── AlertStatus.java
│   ├── service/                          # Pure Domain Services
│   │   └── CorrelationEngine.java        # Security Rules Correlation Engine
│   └── ports/                            # Boundaries and SPIs of the Domain
│       ├── in/                           # Inbound Ports (Use Cases)
│       │   └── ProcessLogUseCase.java
│       └── out/                          # Outbound Ports (External SPIs)
│           ├── AlertRepositoryPort.java
│           ├── EventPublisherPort.java
│           └── NotificationPort.java
│
├── application/                          # Application Orchestration Layer
│   └── service/
│       └── ProcessLogService.java        # Coordinates the core transactional flow
│
└── infrastructure/                       # Infrastructure Adapters & Framework Config
    ├── config/                           # Bean declarations, Kafka, and DB configs
    │   ├── AppConfig.java
    │   ├── KafkaConfig.java              # Virtual Threads Configuration for Kafka
    │   └── DatabaseConfig.java
    ├── adapters/                         # Technology-specific Adapters
    │   ├── in/                           # Inbound Adapters
    │   │   ├── kafka/
    │   │   │   └── KafkaLogConsumerAdapter.java # raw-logs topic consumer
    │   │   └── rest/
    │   │       └── AlertRestController.java     # REST API controller
    │   └── out/                          # Outbound Adapters
    │       ├── database/                 # PostgreSQL JPA persistence
    │       │   ├── SecurityAlertEntity.java
    │       │   ├── JpaSecurityAlertRepository.java
    │       │   └── PostgresAlertRepositoryAdapter.java
    │       ├── kafka/                    # security-alerts topic publisher
    │       │   └── KafkaEventPublisherAdapter.java
    │       └── http/                     # Outgoing Webhook notification via RESTClient
    │           ├── CriticalAlertNotificationDTO.java
    │           └── WebhookNotificationAdapter.java
    └── exception/
        └── GlobalExceptionHandler.java
```

---

## 2. Concurrency Strategy (Java 21 Virtual Threads)

In a highly concurrent SIEM engine, I/O-bound operations (database writes, publishing to messaging queues, outgoing webhook requests) are the typical bottle-necks. 

VigilantStream mitigates this by delegating the execution of Kafka message processing to a **Virtual Thread Task Executor (Project Loom)** inside `KafkaConfig.java`:

- Every single log message consumed from `raw-logs` is handled within its own lightweight virtual thread.
- If a thread blocks (e.g. waiting for a PostgreSQL response or an external Webhook API request), the underlying operating system *Carrier Thread* is unmounted immediately to execute other virtual threads.
- This configuration scales log-ingestion capacities to millions of logs daily with minimal hardware resource usage and no reactive code overhead.

---

## 3. Prerequisites

- **Java Development Kit (JDK):** Version 21 or higher.
- **Maven:** Version 3.9 or higher.
- **Docker & Docker Compose:** To run local databases and messaging infrastructure (Kafka + PostgreSQL).

---

## 4. Local Execution Guide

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

## 5. Pipeline Validation (Ingestion Test)

You can verify the end-to-end integration by manually injecting a log and querying the generated alert.

### 1. Publish a Raw Log Event to Kafka
Send a test log event to the `raw-logs` topic using the Kafka console producer:

```bash
docker exec -it vigilant-stream-kafka kafka-console-producer \
  --bootstrap-server localhost:9092 \
  --topic raw-logs
```

Copy and paste the following JSON payload into the producer console to simulate a high-frequency authentication failure:

```json
{"id": "d748f219-c0c1-4b13-8cfb-d9d15024227f", "source": "firewall-edge-01", "logType": "AUTH", "severity": "MEDIUM", "payload": {"failed_attempts": 6, "username": "admin"}}
```

### 2. Verify Detection in the Database
The correlation engine evaluates this event and triggers the security rule `RULE-002: Brute Force Attempt Detected`, creating a `HIGH` severity alert.

Query the alert database record via the REST API endpoint:

```bash
curl http://localhost:8080/api/v1/alerts/d748f219-c0c1-4b13-8cfb-d9d15024227f
```

### 3. Critical Flow Webhook Trigger
If you push a log event with `severity` set to `CRITICAL` or with a `"malicious_activity": true` flag:
```json
{"source": "waf-web-01", "logType": "WEB", "severity": "CRITICAL", "payload": {"malicious_activity": true, "uri": "/etc/passwd"}}
```
The application will persist the alert, broadcast the security alert to the `security-alerts` Kafka topic, and dispatch an HTTP POST request to the webhook URL configured at `app.webhook.critical-alert-url` concurrently.
