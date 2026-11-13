# Master Guide: CQRS and Saga Patterns in Event-Driven Microservices

This guide provides an in-depth, production-ready explanation of **CQRS (Command Query Responsibility Segregation)** and the **Saga Pattern**, how they differ, how they address distributed data challenges, and how they seamlessly integrate within your **Axon Framework, PostgreSQL, and Apache Kafka** architecture (`account-service`, `customer-service`, `pipeline-service`).

---

## 1. High-Level Executive Summary

A common point of confusion in distributed systems is thinking **CQRS** and **Saga** are alternatives to each other. **They are not.** They solve two entirely distinct architectural challenges:

* **CQRS** is an **internal design pattern** for a single bounded context:  
  *It separates the model that writes/mutates data (Commands) from the model that reads data (Queries).*
* **Saga** is a **cross-service distributed coordination pattern**:  
  *It coordinates a business transaction that spans across multiple microservices without locking databases or using 2-Phase Commit (2PC).*

```mermaid
flowchart TD
    subgraph MicroservicesEcosystem["Distributed Banking Ecosystem"]
        direction TB

        subgraph AccountService["Account Microservice (Bounded Context)"]
            direction TB
            subgraph CQRS_Account["CQRS Inside Account Service"]
                C_Side["Command Side (Write Model)<br/>• Validates business rules<br/>• Aggregates (AccountAggregate)<br/>• Emits Events"]
                Q_Side["Query Side (Read Model)<br/>• Denormalized tables<br/>• Fast lookups<br/>• Optimized for UI"]
                C_Side -.->|"Emits Events"| Q_Side
            end
        end

        subgraph OtherServices["Other Microservices"]
            TransferSvc["Transfer / Payment Service"]
            CustomerSvc["Customer Service"]
        end

        Saga["SAGA Coordinator (Distributed Workflows)<br/>• Coordinates AccountService & TransferService<br/>• Handles multi-step transactions<br/>• Executes compensating actions on failure"]

        AccountService <===>|Kafka Events / Axon Commands| Saga
        OtherServices <===>|Kafka Events / Axon Commands| Saga
    end
```

---

## 2. CQRS (Command Query Responsibility Segregation)

### 2.1 The Problem CQRS Solves
In traditional CRUD applications, the exact same domain model and database tables are used for both writing data and reading data:
```text
Client ──► API ──► Service ──► ORM (JPA/Hibernate) ──► Shared Tables
```
This single-model approach creates major problems as systems grow:
1. **Impedance Mismatch:** The data structure optimal for complex validation and domain rules (normalized, consistent) is terrible for complex search, dashboards, and reporting (requires 10+ joins).
2. **Performance Contention:** Heavy analytical queries lock rows/tables, slowing down high-throughput transaction writes.
3. **Security & Validation Complexity:** Exposing write entities directly to views often leads to over-fetching or accidental exposure of sensitive fields (e.g. internal ledger states).

### 2.2 The CQRS Solution
CQRS splits the application into two distinct paths:

```mermaid
flowchart LR
    Client["Client App"]

    subgraph CommandSide["1. Command Side (Write Model)"]
        CmdGateway["Command Gateway / Bus"]
        CmdHandler["Command Handler"]
        Agg["Aggregate Root (AccountAggregate)"]
        WriteStore[("Event Store / Write DB")]
    end

    subgraph EventStream["Event Streaming"]
        Kafka["Kafka / Axon Event Bus"]
    end

    subgraph QuerySide["2. Query Side (Read Model)"]
        Projector["Event Projector / Listener"]
        ReadDB[("Read DB (Postgres / Elastic / Redis)")]
        QueryHandler["Query Handler"]
        QueryGateway["Query Gateway"]
    end

    Client -->|"POST / PUT (CreateAccountCommand)"| CmdGateway
    CmdGateway --> CmdHandler
    CmdHandler --> Agg
    Agg -->|"Enforces Invariants & Saves"| WriteStore
    WriteStore -->|"Emits Domain Event"| Kafka

    Kafka --> Projector
    Projector -->|"Updates projection table"| ReadDB

    Client -->|"GET /api/v1/accounts/123"| QueryGateway
    QueryGateway --> QueryHandler
    QueryHandler --> ReadDB
```

#### A. The Command Side (Write Side)
* **Objective:** Enforce business invariants and state mutations.
* **Characteristics:**
  * Uses **imperative commands** (e.g. `CreateAccountCommand`, `DepositMoneyCommand`, `WithdrawMoneyCommand`).
  * Commands represent an **intent** and can be **rejected** if business rules fail (e.g., throwing your `AccountException` or `DomainException`).
  * Optimized for correctness and consistency, not query flexibility.
* **Axon Framework Example:**
```java
@Aggregate
public class AccountAggregate {

    @AggregateIdentifier
    private AccountId accountId;
    private Money balance;
    private AccountStatus status;

    protected AccountAggregate() {} // Required by Axon

    @CommandHandler
    public AccountAggregate(CreateAccountCommand command) {
        // Business rule validation
        if (command.initialBalance().amount().compareTo(BigDecimal.ZERO) < 0) {
            throw new AccountException("Initial balance cannot be negative");
        }

        // Apply domain event
        AggregateLifecycle.apply(new AccountCreatedEvent(
            command.accountId(),
            command.customerId(),
            command.branchId(),
            command.accountNumber(),
            command.initialBalance(),
            command.accountTypeCode()
        ));
    }

    @EventSourcingHandler
    public void on(AccountCreatedEvent event) {
        this.accountId = event.accountId();
        this.balance = event.initialBalance();
        this.status = AccountStatus.ACTIVE;
    }
}
```

#### B. The Query Side (Read Side)
* **Objective:** Return data to the user interface as fast as possible.
* **Characteristics:**
  * Uses **queries** (e.g. `GetAccountBalanceQuery`, `FindCustomerAccountsQuery`).
  * Queries never mutate data.
  * Consumes domain events produced by the command side and updates **denormalized read tables** (projections).
  * No expensive SQL `JOIN`s needed at query time; data is already stored exactly in the shape the UI expects.
* **Axon Framework Example:**
```java
@Component
@RequiredArgsConstructor
public class AccountProjection {

    private final AccountViewRepository accountViewRepository;

    @EventHandler
    public void on(AccountCreatedEvent event) {
        AccountView view = new AccountView(
            event.accountId().getValue(),
            event.accountNumber(),
            event.initialBalance().amount(),
            event.initialBalance().currency().name()
        );
        accountViewRepository.save(view); // Plain PostgreSQL read table
    }

    @QueryHandler
    public AccountView handle(GetAccountByIdQuery query) {
        return accountViewRepository.findById(query.accountId())
            .orElseThrow(() -> new AccountException("Account view not found"));
    }
}
```

---

## 3. The Saga Pattern

### 3.1 The Problem Saga Solves
In microservices architectures, each microservice owns its own private database (**Database-per-Service Pattern**). 

Suppose a customer transfers \$500 from Account A to Account B across services:
1. Deduct \$500 from `Account A` in `account-service` (DB 1).
2. Validate fraud limits in `fraud-service` (DB 2).
3. Deposit \$500 to `Account B` in `account-service` (DB 1).
4. Send SMS alert in `notification-service` (DB 3).

If step 3 fails because Account B is closed or frozen, **DB 1 cannot simply execute a database `ROLLBACK` for what already happened in DB 1 and DB 2**.

Historically, systems used **Two-Phase Commit (2PC / XA Transactions)**. However, 2PC is not viable in modern cloud microservices because:
* It requires blocking database locks across network boundaries.
* If one service or network node hangs, all other databases lock up.
* It violates service autonomy and does not scale horizontally.

### 3.2 The Saga Solution
A **Saga** is a sequence of **local transactions**. 
* Each local transaction updates data within a single service and publishes an event or sends a command.
* If a step fails, the Saga coordinates **Compensating Transactions** that undo the changes made by preceding steps in reverse order.

```mermaid
sequenceDiagram
    autonumber
    participant Client
    participant Saga as TransferSaga (Coordinator)
    participant AccA as Account A (AccountService)
    participant AccB as Account B (AccountService)

    Client->>Saga: Start Transfer ($500 from A to B)
    Saga->>AccA: Command: WithdrawMoneyCommand ($500)
    AccA-->>Saga: Event: MoneyWithdrawnEvent ✅
    
    Saga->>AccB: Command: DepositMoneyCommand ($500)
    Note over AccB: Account B is FROZEN / INVALID!
    AccB-->>Saga: Event: DepositFailedEvent ❌

    Note over Saga: FAILURE DETECTED: Trigger Compensating Transaction!
    Saga->>AccA: Compensating Command: RefundMoneyCommand ($500)
    AccA-->>Saga: Event: MoneyRefundedEvent 🔄
    Saga-->>Client: Transfer Failed (Account A refunded)
```

### 3.3 Transaction Classifications in a Saga
A well-designed Saga divides its steps into three categories:

1. **Compensable Transactions:** Steps that can be undone if later steps fail (e.g. deducting money can be compensated by refunding money).
2. **Pivot Transaction:** The "point of no return". Once this step succeeds, the Saga will commit to finishing and will NOT roll back.
3. **Retriable Transactions:** Steps occurring after the pivot transaction that are guaranteed to succeed eventually (e.g. sending notifications, generating receipt records).

---

### 3.4 Saga Implementation Approaches: Choreography vs. Orchestration

| Dimension | **Choreography (Event-Driven)** | **Orchestration (Coordinator-Driven - Axon Style)** |
| :--- | :--- | :--- |
| **How it Works** | Services emit and listen to Kafka events directly without a central brain. | A dedicated Saga class acts as an orchestrator, dispatching commands and tracking status. |
| **Visibility** | Hard to track the whole flow; logic is spread across 5+ services. | Easy to see the complete workflow in one single Saga class. |
| **Coupling** | Looser direct coupling, but higher semantic event coupling. | Services only know their own commands; Saga knows the sequence. |
| **Best For** | Simple workflows (2-3 steps). | Complex, multi-step business processes (4+ steps, e-commerce, banking). |

---

### 3.5 Sagas in Axon Framework (Your Tech Stack)

In Axon Framework, Sagas are stateful event-listening classes managed by the framework:

```java
@Saga
public class TransferSaga {

    @Autowired
    private transient CommandGateway commandGateway;

    private UUID sourceAccountId;
    private UUID targetAccountId;
    private BigDecimal transferAmount;

    @StartSaga
    @SagaEventHandler(associationProperty = "transferId")
    public void handle(TransferInitiatedEvent event) {
        this.sourceAccountId = event.sourceAccountId();
        this.targetAccountId = event.targetAccountId();
        this.transferAmount = event.amount();

        // Step 1: Withdraw from Source
        commandGateway.send(new WithdrawMoneyCommand(
            sourceAccountId, 
            new Money(transferAmount, Currency.USD),
            event.transferId()
        ));
    }

    @SagaEventHandler(associationProperty = "transferId")
    public void handle(MoneyWithdrawnEvent event) {
        // Step 2: Deposit to Target
        commandGateway.send(new DepositMoneyCommand(
            targetAccountId,
            new Money(transferAmount, Currency.USD),
            event.transferId()
        ));
    }

    @EndSaga
    @SagaEventHandler(associationProperty = "transferId")
    public void handle(MoneyDepositedEvent event) {
        log.info("Transfer {} completed successfully!", event.transferId());
    }

    // 🔄 COMPENSATING TRANSACTION
    @SagaEventHandler(associationProperty = "transferId")
    public void handle(DepositFailedEvent event) {
        log.warn("Target deposit failed. Refunding source account {}", sourceAccountId);
        
        // Execute Compensating Action (Undo Step 1)
        commandGateway.send(new RefundMoneyCommand(
            sourceAccountId,
            new Money(transferAmount, Currency.USD),
            event.transferId()
        ));
    }

    @EndSaga
    @SagaEventHandler(associationProperty = "transferId")
    public void handle(MoneyRefundedEvent event) {
        log.info("Saga {} ended after successful compensation.", event.transferId());
    }
}
```

#### Why Axon needs `saga_entry` & `association_value_entry`:
* **`saga_entry`:** Sagas survive application restarts. Axon serializes the `TransferSaga` instance variables (`sourceAccountId`, `transferAmount`, etc.) into this table as JSON/binary.
* **`association_value_entry`:** Links incoming events carrying `transferId = "123"` to the exact running Saga row in PostgreSQL.

---

## 4. In-Depth Side-by-Side Comparison

| Architectural Dimension | **CQRS** | **Saga** |
| :--- | :--- | :--- |
| **Primary Goal** | Segregate data modification (Writes) from data retrieval (Reads). | Ensure data consistency across distributed services without 2PC. |
| **Boundary** | Internal to a service / bounded context. | Spans across multiple services / bounded contexts. |
| **Trigger Mechanism** | Invoked directly by user/API commands and queries. | Triggered by business domain events emitted during a transaction. |
| **State Management** | Aggregates manage current entity state; Projections manage view state. | Saga state machine persists ongoing progress and correlation keys. |
| **Failure Strategy** | Immediate command rejection (fails synchronously, throws exception). | Executes compensating actions asynchronously to undo previous steps. |
| **Consistency Guarantee** | Eventual consistency between Write Store and Read Views. | Eventual consistency across all participating microservice databases. |
| **Associated Axon Tables** | `domain_event_entry`, `snapshot_event_entry` | `saga_entry`, `association_value_entry` |

---

## 5. End-to-End Synergy: How CQRS, Event Sourcing & Saga Work Together

Here is the complete end-to-end lifecycle when a user initiates a transaction in your architecture:

```mermaid
sequenceDiagram
    autonumber
    actor User
    participant Controller as AccountController
    participant CG as CommandGateway
    participant Agg as AccountAggregate (CQRS Write)
    participant ES as EventStore (Postgres)
    participant Saga as TransferSaga
    participant Proj as AccountProjection (CQRS Read)
    participant ViewDB as Postgres View (Read DB)

    User->>Controller: POST /api/v1/accounts/transfer
    Controller->>CG: send(InitiateTransferCommand)
    CG->>Agg: Execute command
    Agg->>Agg: Validate balance > amount
    Agg->>ES: Append(TransferInitiatedEvent)
    
    par CQRS Read Path
        ES-->>Proj: Stream TransferInitiatedEvent
        Proj->>ViewDB: UPDATE account_view SET status = 'PENDING'
    and Saga Coordination Path
        ES-->>Saga: Trigger TransferInitiatedEvent (@StartSaga)
        Saga->>CG: send(WithdrawMoneyCommand)
        CG->>Agg: Execute Withdraw
        Agg->>ES: Append(MoneyWithdrawnEvent)
    end

    User->>Controller: GET /api/v1/accounts/123
    Controller->>ViewDB: SELECT * FROM account_view (Sub-millisecond read!)
    ViewDB-->>User: Return updated balance
```

---

## 6. Production Best Practices & Common Pitfalls

### 1. Always Ensure Idempotency
In distributed systems, networks glitch and Kafka may deliver events more than once (**at-least-once delivery**). 
* Every `@CommandHandler` and `@EventHandler` must check if an operation with a given `transactionId` has already been processed before mutating state or sending duplicate refunds.

### 2. Semantic Rollback, Not Physical Rollback
Compensating transactions **do not erase history**. 
* Never do `DELETE FROM transactions WHERE ...`.
* Instead, insert an offsetting entry: `REFUND $100` or `TRANSFER_CANCELLED`. This maintains complete financial audit trails.

### 3. Handle Compensation Failures
What if the compensating transaction itself fails (e.g. Account A's database is temporarily down during refund)?
* Configure retry policies with exponential backoff.
* If all retries fail, publish a message to a **Dead Letter Queue (DLQ)** and raise a high-priority alert for human manual intervention.

### 4. Keep Sagas Stateless Regarding Business Rules
* Sagas should **coordinate**, not perform calculations or validations.
* The decision whether an account has sufficient balance belongs inside `AccountAggregate`, never inside `TransferSaga`.
* The Saga simply routes commands based on incoming success/failure events.
