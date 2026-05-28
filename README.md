# VigilantStream - SIEM Core Engine

VigilantStream es el motor de correlación y procesamiento de logs en tiempo real para un SIEM corporativo. Está diseñado e implementado bajo los principios de **Arquitectura Hexagonal (Ports & Adapters)** y **DDD (Domain-Driven Design)**, maximizando la inmutabilidad y la concurrencia eficiente mediante **Java 21 (Virtual Threads - Project Loom)**.

---

## 1. Estructura de Arquitectura y Paquetes

El proyecto sigue una separación estricta de responsabilidades, asegurando que las reglas de negocio (seguridad, correlación) no dependan de frameworks de transporte (Kafka) o de persistencia (PostgreSQL/Spring Data).

```text
com.vigilantstream
│
├── domain/                               # Core del dominio (Reglas de negocio puro)
│   ├── model/                            # Modelos inmutables (Records) y enums
│   │   ├── LogEvent.java                 # Contrato de Log normalizado
│   │   ├── SecurityAlert.java            # Contrato de Alerta de seguridad
│   │   ├── LogSeverity.java
│   │   └── AlertStatus.java
│   ├── service/                          # Lógica de dominio pura
│   │   └── CorrelationEngine.java        # Motor de correlación de reglas de seguridad
│   └── ports/                            # Interfaces de comunicación del dominio
│       ├── in/                           # Puertos de entrada (Casos de uso)
│       │   └── ProcessLogUseCase.java
│       └── out/                          # Puertos de salida (Hacia el exterior)
│           ├── AlertRepositoryPort.java
│           ├── EventPublisherPort.java
│           └── NotificationPort.java
│
├── application/                          # Casos de uso de la aplicación
│   └── service/
│       └── ProcessLogService.java        # Orquestador del flujo transaccional
│
└── infrastructure/                       # Adaptadores tecnológicos y frameworks
    ├── config/                           # Configuraciones de beans, Kafka y DB
    │   ├── AppConfig.java
    │   ├── KafkaConfig.java              # Configuración de Virtual Threads para Kafka
    │   └── DatabaseConfig.java
    ├── adapters/                         # Adaptadores de entrada y salida
    │   ├── in/                           # Entrada (Inbound Adapters)
    │   │   ├── kafka/
    │   │   │   └── KafkaLogConsumerAdapter.java # Consumidor raw-logs
    │   │   └── rest/
    │   │       └── AlertRestController.java     # Endpoint API Rest
    │   └── out/                          # Salida (Outbound Adapters)
    │       ├── database/                 # Persistencia JPA Postgres
    │       │   ├── SecurityAlertEntity.java
    │       │   ├── JpaSecurityAlertRepository.java
    │       │   └── PostgresAlertRepositoryAdapter.java
    │       ├── kafka/                    # Publicador security-alerts
    │       │   └── KafkaEventPublisherAdapter.java
    │       └── http/                     # Despacho de Webhooks RESTClient
    │           ├── CriticalAlertNotificationDTO.java
    │           └── WebhookNotificationAdapter.java
    └── exception/
        └── GlobalExceptionHandler.java
```

---

## 2. Estrategia de Concurrencia (Java 21 Virtual Threads)

En un SIEM altamente concurrente, el cuello de botella suele ser la E/S bloqueante (persistencia en base de datos, llamadas HTTP a webhooks, publicaciones a Kafka). 

VigilantStream soluciona esto delegando el procesamiento de mensajes de Kafka a un **Executor de Hilos Virtuales (Project Loom)** en `KafkaConfig.java`:

- Cada mensaje consumido de la cola `raw-logs` se procesa dentro de un hilo virtual ultra-liviano.
- Si el procesamiento bloquea el hilo (por ejemplo, guardando en PostgreSQL o esperando la respuesta del Webhook HTTP), el *Carrier Thread* físico del sistema operativo es liberado inmediatamente para procesar otros hilos virtuales.
- Esto permite escalar la capacidad de procesamiento de logs a millones de eventos diarios utilizando una huella mínima de hardware.

---

## 3. Requisitos Previos

- **Java Development Kit (JDK):** Versión 21 o superior.
- **Maven:** Versión 3.9 o superior.
- **Docker & Docker Compose:** Para instanciar los servicios requeridos (Kafka + PostgreSQL).

---

## 4. Instrucciones para Levantamiento en Local

### Paso 1: Iniciar PostgreSQL y Kafka
El proyecto contiene un archivo `docker-compose.yml` en la raíz. Levántalo ejecutando:

```bash
docker-compose up -d
```

Este comando iniciará:
1. **PostgreSQL** expuesto en el puerto `5432` con la base de datos `vigilantstream`.
2. **Apache Kafka (KRaft mode)** expuesto en el puerto `9092` sin necesidad de Zookeeper.

### Paso 2: Ejecutar la Aplicación Spring Boot
Usa el plugin de Spring Boot para compilar e iniciar la aplicación en entorno de desarrollo:

```bash
mvn spring-boot:run
```

La aplicación leerá el archivo de configuración `src/main/resources/application.yml` y se conectará automáticamente a la base de datos y a Kafka. Las tablas se inicializarán de forma transparente a través de JPA/Hibernate.

---

## 5. Validación del Pipeline (Prueba de Ingesta)

Para verificar que el flujo completo funciona de manera correcta, puedes enviar un log de prueba y validar la alerta resultante.

### 1. Publicar un Evento Crudo a Kafka
Envía un payload de prueba al tópico `raw-logs` usando el productor de consola integrado de Kafka:

```bash
docker exec -it vigilant-stream-kafka kafka-console-producer \
  --bootstrap-server localhost:9092 \
  --topic raw-logs
```

Pega el siguiente JSON de ejemplo en la consola de Kafka para simular una actividad sospechosa (Brute Force):

```json
{"id": "d748f219-c0c1-4b13-8cfb-d9d15024227f", "source": "firewall-edge-01", "logType": "AUTH", "severity": "MEDIUM", "payload": {"failed_attempts": 6, "username": "admin"}}
```

### 2. Verificar Detección en la Base de Datos
El motor de correlación evaluará el evento y detectará que supera el límite de intentos permitidos (Regla `RULE-002: Brute Force Attempt Detected`), generando una alerta de nivel `HIGH`. 

Consulta la alerta generada realizando una petición GET HTTP a la API REST de VigilantStream:

```bash
curl http://localhost:8080/api/v1/alerts/d748f219-c0c1-4b13-8cfb-d9d15024227f
```

### 3. Flujo Crítico (Webhook)
Si ingresas un log con severidad `CRITICAL` o con una bandera de `"malicious_activity": true`:
```json
{"source": "waf-web-01", "logType": "WEB", "severity": "CRITICAL", "payload": {"malicious_activity": true, "uri": "/etc/passwd"}}
```
El sistema persistirá la alerta, publicará el evento en el tópico Kafka `security-alerts` y despachará una notificación webhook JSON (según la URL en `app.webhook.critical-alert-url`) de manera inmediata y no bloqueante.
