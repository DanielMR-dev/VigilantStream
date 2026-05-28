# Skill: Virtual Threads Optimization & Pinning Mitigation in Java SIEM Cores

Este documento sirve como manual de referencia técnica y guía de buenas prácticas para los agentes que desarrollen, planifiquen y revisen la lógica concurrente del proyecto **VigilantStream** usando **Virtual Threads (Project Loom)**, Spring Boot 3.x, Apache Kafka y PostgreSQL.

---

## 1. Contexto: ¿Qué es el Carrier Thread Pinning?

En Java 21+, los hilos virtuales (*Virtual Threads*) se ejecutan montados sobre hilos de la plataforma tradicionales, llamados **Carrier Threads** (gestionados por un pool `ForkJoinPool` interno de la JVM).

El **Carrier Thread Pinning** (o anclaje de hilos) ocurre cuando un hilo virtual realiza una operación bloqueante (de red, archivos, base de datos o sincronización) mientras se encuentra en un estado que impide a la JVM desmontarlo de su Carrier Thread físico. Esto satura el pool físico de la JVM y degrada el rendimiento al nivel de un sistema síncrono tradicional (o peor).

### Causas principales de Pinning en Spring Boot:
1. **Bloques `synchronized`**: Si un hilo virtual ejecuta una sección protegida por `synchronized` y realiza una operación de E/S o llamada de red en su interior, se produce pinning.
2. **Métodos nativos u operaciones de OS**: Llamadas a librerías nativas de C/C++ vía JNI.

---

## 2. Cómo Detectar el Pinning en Desarrollo

Para diagnosticar el anclaje de hilos virtuales, los agentes deben proponer correr la aplicación con la siguiente bandera de la JVM activa en el entorno de pruebas o desarrollo:

```bash
-Djdk.tracePinnedThreads=full
```

### Ejemplo de salida en logs cuando ocurre Pinning:
```text
Thread[#34,ForkJoinPool-1-worker-1,5,CarrierThreads]
    java.base/java.lang.VirtualThread$PinnedThreadPrinter.print(VirtualThread.java:2607)
    java.base/java.lang.VirtualThread.park(VirtualThread.java:585)
    java.base/java.lang.System$2.parkVirtualThread(System.java:2647)
    ...
    com.vigilantstream.infrastructure.adapters.out.database.PostgresAdapter.save(PostgresAdapter.java:42) <== Synchronized method blocking on DB!
```

---

## 3. Estrategias de Mitigación en VigilantStream

### Regla 1: Reemplazar `synchronized` con `ReentrantLock`
Cuando se deban proteger secciones críticas contra condiciones de carrera que involucren operaciones de E/S o DB, se debe cambiar la palabra clave `synchronized` por `ReentrantLock`.

* **Incorrecto (Causa Pinning si `processAlert` bloquea):**
  ```java
  public synchronized void processAlert(SecurityAlert alert) {
      alertRepository.save(alert); // Bloqueo de base de datos
  }
  ```

* **Correcto (No causa Pinning):**
  ```java
  import java.util.concurrent.locks.ReentrantLock;

  private final ReentrantLock lock = new ReentrantLock();

  public void processAlert(SecurityAlert alert) {
      lock.lock();
      try {
          alertRepository.save(alert);
      } finally {
          lock.unlock();
      }
  }
  ```

### Regla 2: Evitar ThreadLocal de Larga Duración
Los hilos virtuales son efímeros e incontables (se pueden crear millones). El uso intensivo de `ThreadLocal` con objetos pesados consumirá memoria rápidamente.
- **Alternativa**: Utilizar **Scoped Values** (Java 21 Preview/Standard) para pasar datos contextuales a lo largo de las capas (por ejemplo, contextos de auditoría de seguridad).

---

## 4. Afinación de HikariCP para Virtual Threads

Con hilos tradicionales (uno por petición), el tamaño del pool de conexiones HikariCP suele limitarse a `10-20` para evitar la sobrecarga de cambio de contexto del OS. Con hilos virtuales, podemos tener miles de peticiones compitiendo por conexiones al mismo tiempo.

### Fórmula de Optimización del Pool para VigilantStream:
En `application.yml`, el pool de conexiones debe configurarse con:
- `maximum-pool-size`: Ajustado entre `30` y `50` para evitar cuellos de botella en la adquisición de conexiones JDBC (que bloquean sockets físicamente).
- `connection-timeout`: Reducido a `10000ms` - `15000ms`. Si hay congestión masiva, los hilos virtuales no deben quedar bloqueados indefinidamente esperando la conexión JDBC, evitando agotar los recursos de la máquina virtual.

---

## 5. Diseño de Consumidores Kafka con Loom

Para garantizar que el procesamiento de logs sea no-bloqueante, en los consumidores de Kafka siempre se debe usar:
1. **Ingestión Asíncrona**: No realizar procesamiento secuencial pesado sobre el hilo de polling de Kafka.
2. **SimpleAsyncTaskExecutor**: Utilizar este Executor de Spring configurado con `setVirtualThreads(true)` dentro de `ConcurrentKafkaListenerContainerFactory` para delegar la deserialización, validación, correlación y persistencia de cada log a un hilo virtual independiente.
