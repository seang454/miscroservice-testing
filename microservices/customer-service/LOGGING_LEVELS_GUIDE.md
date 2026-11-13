# Logging Levels & Axon Diagnostics In-Depth Guide

This guide provides an exhaustive, practical breakdown of every logging level in Spring Boot and the Axon Framework. It explains **what the engine prints behind the scenes**, **the exact performance and storage impact**, **concrete code examples**, and **how each level behaves when commands or queries fail**.

---

## 1. The Global Logging Spectrum

Spring Boot uses SLF4J backed by Logback. The log levels follow a strict mathematical threshold:

$$\text{TRACE (10)} < \text{DEBUG (20)} < \text{INFO (30)} < \text{WARN (40)} < \text{ERROR (50)} < \text{FATAL (60)} < \text{OFF (100)}$$

```mermaid
flowchart LR
    direction LR
    T["TRACE<br/>(Every Byte & Loop)"] --> D["DEBUG<br/>(Routing & Payloads)"]
    D --> I["INFO<br/>(Startup & Events)"]
    I --> W["WARN<br/>(Recoverable Issues)"]
    W --> E["ERROR<br/>(Crashes & Failures)"]
    E --> F["FATAL<br/>(Process Dying)"]
    F --> O["OFF<br/>(Total Silence)"]
```

> [!IMPORTANT]
> When you configure a level (for example, `logging.level.org.axonframework=WARN`), the logger **suppresses** all messages strictly below that level (`INFO`, `DEBUG`, `TRACE`) and **only permits** messages at or above it (`WARN`, `ERROR`, `FATAL`).

---

# 2. Exhaustive Level-by-Level Breakdown

---

### Level 1: `OFF` (Total Silence)

#### What it is:
A special configuration level that disables 100% of logging output for the targeted package or class.

#### What Axon / Spring does under the hood:
* The logging library checks `logger.isErrorEnabled()`, which immediately evaluates to `false`.
* Zero string formatting occurs; zero I/O writes hit the disk or console.
* **Important:** Java exceptions are **still thrown** and continue up the call stack to your `@RestControllerAdvice`. Only the text dump to the console is turned off.

#### When to use:
1. **Silencing Expected Business Errors:** When querying an invalid UUID or phone number throws an exception that you already translate into a clean JSON response (e.g. `404 NOT_FOUND` or `409 CONFLICT`).
2. **Third-party noise reduction:** Suppressing chatty third-party dependencies whose logs provide zero diagnostic value.

#### Practical Example in `application.yaml`:
```yaml
logging:
  level:
    # Stop Axon from printing 100-line stack traces for normal 404s
    org.axonframework.commandhandling.SimpleCommandBus: off
    org.axonframework.modelling.command: off
```

#### Terminal Output:
```text
(Completely empty - terminal remains 100% clean)
```

---

### Level 2: `TRACE` (Microscopic Diagnostic Detail)

#### What it is:
The most verbose log level possible. Captures low-level internal lifecycle hooks, thread scheduling, individual byte allocations, and lock acquisitions.

#### What Axon / Spring does under the hood:
* Logs entry and exit points for almost every internal method.
* Logs full payload serializers, JSON/Avro byte buffers, interceptor chain propagation, and unit-of-work lifecycle states (`PREPARE_COMMIT`, `COMMIT`, `AFTER_COMMIT`, `CLEANUP`).
* **Performance Impact:** Extreme. Can slow down request throughput by 80% to 95% due to continuous disk I/O and CPU context switching.

#### When to use:
* Suspecting concurrency race conditions, lock contention, or thread deadlocks inside the Axon Event Sourcing repository.
* Debugging custom message interceptors or serialization transformers at the byte level.
* ⚠️ **Never enable in production or shared environments.**

#### Sample Terminal Output with `TRACE`:
```text
2026-11-01T12:50:01.101 DEBUG [axon-worker-1] o.a.m.u.DefaultUnitOfWork : Registering phase action [PREPARE_COMMIT] for unit of work...
2026-11-01T12:50:01.102 TRACE [axon-worker-1] o.a.m.i.CorrelationDataInterceptor : Attaching correlation data [traceId=4b8a2e1f] to message [ChangePhoneNumberCommand]
2026-11-01T12:50:01.103 TRACE [axon-worker-1] o.a.e.EventSourcingRepository : Acquiring lock for aggregate identifier [7cd0ee39-e4e2-422b-b3f2-d5dafd0bd050]
2026-11-01T12:50:01.104 TRACE [axon-worker-1] o.a.e.EventStore : Reading stream from sequence number 0 for aggregate [7cd0ee39-...]
```

---

### Level 3: `DEBUG` (Troubleshooting & Routing Inspection)

#### What it is:
Detailed operational information useful during development, staging, or root-cause analysis without drowning in byte-level noise.

#### What Axon / Spring does under the hood:
* Prints each Command and Event as it is dispatched.
* Displays which `@CommandHandler` or `@EventHandler` method was selected to process the message.
* Shows whether an Aggregate was loaded from the cache, snapshot, or replayed from the raw event stream.

#### When to use:
* **The "Nothing Happened" Problem:** You dispatched a command from Postman, but the database didn't change and no error was returned. `DEBUG` shows whether the command reached the aggregate or got dropped by an interceptor.
* Verifying whether your `@EventHandler` projections are actively receiving events.

#### Sample Terminal Output with `DEBUG`:
```text
2026-11-01T12:52:10.412 DEBUG [io-20260-exec-1] o.a.c.SimpleCommandBus : Dispatching command [co.istad.dara.customer_service.domain.command.ChangePhoneNumberCommand]
2026-11-01T12:52:10.414 DEBUG [io-20260-exec-1] o.a.m.c.AggregateAnnotationCommandHandler : Successfully resolved handler method [public co.istad.dara.common.domain.valueobject.CustomerId co.istad.dara.customer_service.domain.aggregate.CustomerAggregate.handler(...)]
2026-11-01T12:52:10.420 DEBUG [io-20260-exec-1] o.a.e.EventSourcingRepository : Aggregate [7cd0ee39-...] loaded with sequence number 1.
```

---

### Level 4: `INFO` (The Standard Benchmark)

#### What it is:
High-level milestone events confirming that the service is running as designed.

#### What Axon / Spring does under the hood:
* Emits server startup details (listening ports, active Spring profiles, database connection pool initializations).
* Logs projection tracking token registrations (e.g. `customer-group` processor assigned to segment 0).
* Emits logs you manually write using `log.info(...)`.

#### When to use:
* Standard local development when building features.
* Tracking key business milestones (e.g., `log.info("Customer {} successfully created", customerId)`).

#### Sample Terminal Output with `INFO`:
```text
2026-11-01T12:54:02.100  INFO 21450 --- [customer] [main] c.i.d.c.CustomerServiceApplication       : Starting CustomerServiceApplication using Java 21 on Windows...
2026-11-01T12:54:04.220  INFO 21450 --- [customer] [stomer-group]-0] o.a.e.TrackingEventProcessor     : Worker assigned to segment Segment[0/0] for processing
2026-11-01T12:54:05.112  INFO 21450 --- [customer] [io-20260-exec-2] c.i.d.c.r.CustomerController     : Create customer request received for: John Doe
```

---

### Level 5: `WARN` (Recoverable Anomalies & Precautions)

#### What it is:
Indicates an unexpected condition or sub-optimal situation that the system was able to tolerate, recover from, or retry automatically.

#### What Axon / Spring does under the hood:
* Logs transient network reconnects to Eureka or Kafka brokers.
* Logs optimistic locking conflicts where Axon automatically retries the command against the Event Store.
* Logs deprecation warnings or slow query thresholds.

#### When to use:
* **Production standard:** Running live production clusters with `WARN` preserves disk capacity while ensuring all suspicious behavior is tracked.
* Detecting degraded states before they trigger full outages.

#### Sample Terminal Output with `WARN`:
```text
2026-11-01T12:55:14.331  WARN 21450 --- [customer] [io-20260-exec-4] c.n.d.s.t.d.RetryableEurekaHttpClient : Request execution failed with message: Connection refused. Retrying on next server...
2026-11-01T12:55:15.002  WARN 21450 --- [customer] [axon-worker-3] o.a.e.EventSourcingRepository          : Optimistic locking conflict detected for aggregate [7cd0ee39-...]. Retrying command execution...
```

---

### Level 6: `ERROR` (Actionable Failures)

#### What it is:
A major failure that prevented a business operation or use case from completing. Demands investigation or alerting.

#### What Axon / Spring does under the hood:
* Captures uncaught exceptions from command handlers, event processors, and projection threads.
* Serializes failed events into the Dead Letter Queue (`dead_letter_entry`) when projections crash.
* Logs full stack traces by default so on-call engineers can identify line numbers.

#### When to use:
* Hooked directly to monitoring agents (Prometheus, Datadog, ELK, Sentry, PagerDuty).
* Unhandled runtime exceptions, database crashes, failed external HTTP calls.

#### Sample Terminal Output with `ERROR`:
```text
2026-11-01T12:56:01.884 ERROR 21450 --- [customer] [stomer-group]-0] o.a.e.d.jpa.JpaSequencedDeadLetterQueue : Adding dead letter with message id [fbac5005-...] because [ResponseStatusException: Segment not found]
2026-11-01T12:56:01.890 ERROR 21450 --- [customer] [io-20260-exec-1] o.a.c.SimpleCommandBus                 : Command [ChangePhoneNumberCommand] resulted in an exception: The aggregate was not found in the event store
org.axonframework.modelling.command.AggregateNotFoundException: The aggregate was not found in the event store
	at org.axonframework.eventsourcing.EventSourcingRepository.doLoadWithLock(EventSourcingRepository.java:133)
	at co.istad.dara.customer_service.application.CustomerServiceImpl.changePhoneNumber(CustomerServiceImpl.java:47)
```

---

### Level 7: `FATAL` (System Catastrophe)

#### What it is:
Catastrophic events that cause the application process or JVM to abort or shut down completely.

#### What happens:
* OutOfMemoryErrors (`java.lang.OutOfMemoryError`).
* Corrupted database file headers or missing required infrastructure that forces `SpringApplication.run()` to abort during boot.

---

# 3. Environment Strategy Comparison

| Log Level | Development (Local Machine) | Staging / QA | Production (Live Banking) |
| :--- | :---: | :---: | :---: |
| **`TRACE`** | Only when profiling framework bugs | ❌ Never | ❌ Strictly Forbidden |
| **`DEBUG`** | Enabled on project packages (`co.istad`) | Enabled temporarily for testing | ❌ Off (too slow/expensive) |
| **`INFO`** |  Default for root & libraries |  Default root level |  Default root level |
| **`WARN`** | Normal |  Monitored |  Primary operational level |
| **`ERROR`** | Investigated immediately | Alerted on | Linked to PagerDuty / Sentry |
| **`OFF`** | Set on `SimpleCommandBus` to mute 404 noise | Optional | Optional |

---

# 4. Production-Ready Configuration Blueprint

Below is the recommended configuration template for your microservices' `application.yaml`:

```yaml
logging:
  pattern:
    # Color-coded format with process ID and clean timestamp
    console: "%clr(%d{yyyy-MM-dd HH:mm:ss.SSS}){faint} %clr(%5p) %clr(${PID}){magenta} %clr(---){faint} %clr([%15.15t]){faint} %clr(%-40.40logger{39}){cyan} %clr(:){faint} %m%n"
  
  level:
    # 1. Root baseline
    root: info
    
    # 2. Your project business code (Keep at DEBUG in local dev, INFO in prod)
    co.istad.dara.customer_service: debug
    
    # 3. Silence repetitive Axon CommandBus stack traces (already handled by GlobalExceptionHandler)
    org.axonframework.commandhandling.SimpleCommandBus: off
    org.axonframework.modelling.command: off
    
    # 4. Keep Event Processor warnings visible to catch DeadLetter events
    org.axonframework.eventhandling: warn
    
    # 5. Database SQL & Transaction debugging (set to DEBUG only when inspecting queries)
    org.hibernate.SQL: warn
    org.hibernate.type.descriptor.sql: warn
```
