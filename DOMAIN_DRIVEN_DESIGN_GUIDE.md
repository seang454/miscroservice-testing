# Domain-Driven Design (DDD) Master Guide

This guide provides an exhaustive, practical breakdown of **Domain-Driven Design (DDD)**, divided into **Strategic Design** (architecture, business modeling, system boundaries) and **Tactical Patterns** (code-level implementations, invariants, and patterns). 

Every concept includes concrete examples from your **Core Banking, Debezium CDC, and Event-Driven Microservices Architecture** (`pipeline-service`, `account-service`, `customer-service`, `iam-service`).

---

## High-Level Architecture Overview

```mermaid
flowchart TD
    subgraph Strategic["1. Strategic Design (Architecture & Boundaries)"]
        direction TB
        Domain["Domain (Banking Ecosystem)"]
        
        Domain --> Core["Core Domain (Ledger & Balances)"]
        Domain --> Generic["Generic Subdomain (IAM / Auth0)"]
        Domain --> Supporting["Supporting Subdomain (Reporting / XML Parsing)"]
        
        Core --> BC_Acc["Bounded Context: Account Service"]
        Generic --> BC_IAM["Bounded Context: IAM Service"]
        Supporting --> BC_Pipe["Bounded Context: Pipeline Service"]
        
        BC_Acc <-->|Context Map: Kafka CDC Events| BC_Pipe
        BC_Acc <-->|Context Map: OAuth2 JWT Scopes| BC_IAM
        
        BC_Acc --- UL["Ubiquitous Language (Terms & Rules)"]
    end

    subgraph Tactical["2. Tactical Patterns (Inside a Bounded Context)"]
        direction TB
        AR["Aggregate Root (Account)"]
        ENT["Internal Entity (Transaction)"]
        VO["Value Object (Money, AccountId)"]
        EVT["Domain Event (MoneyTransferredEvent)"]
        REPO["Repository (AccountRepository)"]
        DS["Domain Service (FundTransferService)"]
        FAC["Factory (AccountFactory)"]
        
        AR -->|contains & protects| ENT
        AR -->|composed of| VO
        AR -->|publishes when state changes| EVT
        REPO -->|persists & hydrates| AR
        DS -->|orchestrates across| AR
        FAC -->|instantiates in valid state| AR
    end

    Strategic ==>|Defines Boundaries & Context for| Tactical
```

---

# Part 1: Strategic Design (The "Why" and "What")

Strategic Design is about organizing large software systems around real business needs. It answers:
* *What is our core competitive advantage?*
* *Where are the team boundaries?*
* *How do different microservices communicate without corrupting each other's data?*

---

### 1. Domain
* **Definition:** The complete problem area, sphere of knowledge, and business operations that an organization conducts.
* **Core Banking Example:** **Commercial & Retail Banking Operations**. This encompasses loan processing, savings and checking accounts, real-time ledger accounting, wire transfers, regulatory compliance, and customer KYC (Know Your Customer).

---

### 2. Sub-domains (Decomposing the Big Problem)
A large domain is too complicated for a single team or model. It is sliced into three distinct types of Sub-domains:

```mermaid
graph LR
    subgraph Domain["Banking Domain"]
        CD["Core Domain<br/>(Custom-built, High ROI,<br/>Secret Sauce)"]
        SD["Supporting Subdomain<br/>(Custom-built,<br/>No competitive edge)"]
        GD["Generic Subdomain<br/>(Buy or Use Library,<br/>Standard Solution)"]
    end
```

#### A. Core Domain (Your "Secret Sauce")
* **Definition:** The specific capabilities that distinguish your business from competitors. It provides highest business value and deserves your top engineering talent.
* **Banking Example:** **Double-Entry General Ledger, High-Throughput CDC Reconciliation, Real-Time Balance Management**. 
  * *In your project:* `account-service` and `pipeline-service` capturing Oracle 19c transactional change streams with millisecond latency.

#### B. Supporting Subdomain
* **Definition:** Custom software necessary for business operations, but not a competitive differentiator.
* **Banking Example:** **Core Banking XML Parser & Normalizer** (`XmlStringDeserializer`). Translating proprietary legacy Oracle XML CLOB structures into normalized event payloads.

#### C. Generic Subdomain
* **Definition:** Standard industry problems with no custom competitive advantage.
* **Banking Example:** **Authentication & Security** (`iam-service`), OAuth2 Authorization Server, OpenID Connect, SMS / Email OTP providers. (You use Spring Security OAuth2 / Keycloak rather than inventing custom encryption).

---

### 3. Ubiquitous Language (The Shared Dictionary)
* **Definition:** A rigorous, shared vocabulary co-created by **software engineers** and **domain experts (bankers, auditors)** that is used consistently across meetings, user stories, code, database schemas, and Kafka topics.

#### ❌ Bad Example (Technical Jargon):
```java
// What the developer wrote without Ubiquitous Language:
public class RecordProcessor {
    public void processData(Map<String, Object> input) {
        if ((Double) input.get("val") < 0) {
            updateFlag(true);
        }
    }
}
```

#### ✅ Good Example (Ubiquitous Language):
```java
// Matches exact banking domain concepts:
public class Account {
    public void postDebit(Money amount) {
        if (this.balance.isLessThan(amount)) {
            throw new InsufficientFundsException(this.accountId, amount);
        }
        this.balance = this.balance.subtract(amount);
    }
}
```

---

### 4. Context & Bounded Context (Boundary of Meaning)
* **Definition:** The explicit boundary within which a specific domain model and its Ubiquitous Language applies. Outside this boundary, words can have different meanings.

#### The Problem of a Single Model (Monolithic Trap):
What does **"User"** mean?
* To the **Security Team**: A login ID, hashed password, 2FA secret, and JWT scopes.
* To the **Account Team**: An account holder with daily withdrawal limits, credit rating, and tax identification number.
* To the **Marketing Team**: A lead with email open rates, campaign tracking, and referral codes.

#### The Bounded Context Solution:

```mermaid
flowchart LR
    subgraph IAM_Context["IAM Bounded Context (iam-service)"]
        U1["User Entity<br/>- username<br/>- passwordHash<br/>- roles"]
    end

    subgraph Account_Context["Account Bounded Context (account-service)"]
        U2["AccountHolder Entity<br/>- customerId<br/>- dailyLimit<br/>- taxId"]
    end

    subgraph Marketing_Context["Marketing Context"]
        U3["Lead Entity<br/>- email<br/>- campaignCode"]
    end

    IAM_Context -.->|OAuth2 Token (sub=customerId)| Account_Context
```
Each microservice is its own **Bounded Context**. The code models remain clean, focused, and decoupled.

---

### 5. Context Map (How Services Integrate)
* **Definition:** A diagram and contract describing how Bounded Contexts exchange data without corrupting each other's domain models.

| Pattern | Explanation | Project Example |
| :--- | :--- | :--- |
| **Published Language / Event-Driven** | Upstream produces standard schemas (e.g., Avro in Schema Registry); downstream subscribes. | Debezium publishes Avro `Envelope` events on Kafka topic `ITP.CORE_BANKING.RECORD_XML`. |
| **Anti-Corruption Layer (ACL)** | A translation adapter that converts messy external models into clean internal domain objects. | `pipeline-service`'s [`XmlStringDeserializer<Data>`](file:///microservices/pipeline-service/src/main/java/co/istad/dara/pipeline_service/stream/XmlStringDeserializer.java) converts legacy Oracle XML CLOBs into clean Java DTOs. |
| **Customer / Supplier** | Upstream plans releases according to downstream requirements. | `account-service` dictates the account query schema needed by `account-query-service`. |

---

# Part 2: Tactical Patterns (The "How" in Code)

Tactical patterns guide you in writing clean, expressive, and maintainable object-oriented code inside a single Bounded Context.

---

### 1. Entities vs. Value Objects

```mermaid
classDiagram
    class Account {
        <<Entity / Aggregate Root>>
        +AccountId id
        +Money balance
        +AccountStatus status
    }
    class AccountId {
        <<Value Object>>
        +String value
    }
    class Money {
        <<Value Object>>
        +BigDecimal amount
        +Currency currency
        +add(Money)
        +subtract(Money)
    }

    Account *-- AccountId
    Account *-- Money
```

#### A. Value Object (VO)
* **Definition:** An object defined solely by its **attributes**, having **no identity**. It is **immutable** (cannot be altered after creation).
* **Equality:** Two Value Objects with identical properties are considered equal.
* **Code Example:**
  ```java
  public record Money(BigDecimal amount, Currency currency) {
      public Money {
          if (amount == null || amount.compareTo(BigDecimal.ZERO) < 0) {
              throw new IllegalArgumentException("Amount cannot be negative");
          }
      }

      public Money add(Money other) {
          if (!this.currency.equals(other.currency)) {
              throw new CurrencyMismatchException("Cannot add " + other.currency + " to " + this.currency);
          }
          return new Money(this.amount.add(other.amount), this.currency);
      }
  }
  ```

#### B. Entity
* **Definition:** An object defined by its persistent **identity** that continues through different states over time.
* **Equality:** Two entities are equal if and only if their unique identifiers match, regardless of other attributes.
* **Code Example:**
  ```java
  public class Customer {
      private final CustomerId id; // Identity
      private String phoneNumber;   // Can change over time
      private Email email;

      public Customer(CustomerId id, String phoneNumber, Email email) {
          this.id = id;
          this.phoneNumber = phoneNumber;
          this.email = email;
      }

      @Override
      public boolean equals(Object o) {
          if (this == o) return true;
          if (!(o instanceof Customer that)) return false;
          return Objects.equals(id, that.id);
      }
  }
  ```

---

### 2. Aggregates & Aggregate Root (Consistency Boundary)
* **Definition:** A cluster of associated entities and value objects treated as a single atomic boundary for data modifications and business rule validation.
* **Aggregate Root:** The primary entity acting as the "gateway." Outside callers **cannot** directly mutate objects inside the aggregate.

```mermaid
sequenceDiagram
    autonumber
    actor Client as Transfer Service
    participant AR as Account (Aggregate Root)
    participant Tx as Transaction (Internal Entity)

    Client->>AR: account.debit(Money $100)
    Note over AR: 1. Validates invariant:<br/>Balance >= $100<br/>Account is ACTIVE
    AR->>AR: Deduct balance
    AR->>Tx: Append new Transaction(type=DEBIT, amount=$100)
    AR-->>Client: Return Success & emit AccountDebitedEvent
```

#### Practical Invariants Enforced by Aggregate:
```java
public class Account { // Aggregate Root
    private final AccountId id;
    private Money balance;
    private AccountStatus status;
    private final List<Transaction> transactions = new ArrayList<>();

    // Business Invariant: Balance cannot drop below zero; Account must be ACTIVE
    public void debit(Money amount) {
        if (this.status != AccountStatus.ACTIVE) {
            throw new AccountInactiveException(this.id);
        }
        if (this.balance.isLessThan(amount)) {
            throw new InsufficientFundsException("Cannot debit " + amount + " from balance " + this.balance);
        }

        this.balance = this.balance.subtract(amount);
        this.transactions.add(new Transaction(UUID.randomUUID(), TransactionType.DEBIT, amount, Instant.now()));
    }

    // Encapsulation: Outside code gets an UNMODIFIABLE list
    public List<Transaction> getTransactions() {
        return Collections.unmodifiableList(transactions);
    }
}
```

---

### 3. Repositories
* **Definition:** An abstraction providing the illusion of an in-memory collection of Aggregates. 
* **Crucial Rule:** Repositories only load and persist **Aggregate Roots**. You never create a `TransactionRepository` if `Transaction` is an internal entity of `Account`.

```java
public interface AccountRepository {
    Optional<Account> findById(AccountId id);
    void save(Account account);
    void delete(AccountId id);
}
```
* **Infrastructure Implementation:** Spring Data JPA, Hibernate, or JDBC will implement this interface in the `infrastructure` layer.

---

### 4. Domain Events
* **Definition:** An immutable message representing something critical that **has already happened** in the domain.
* **Naming:** Always in past tense: `AccountOpenedEvent`, `MoneyTransferredEvent`, `TombstoneRecordedEvent`.

```java
public record MoneyTransferredEvent(
    UUID eventId,
    String fromAccountId,
    String toAccountId,
    BigDecimal amount,
    String currency,
    Instant occurredOn
) {}
```

#### Integration with Kafka & Debezium:
1. Oracle 19c transaction commits.
2. Debezium LogMiner captures Redo Log entry.
3. Published to Kafka topic `ITP.CORE_BANKING.RECORD_XML`.
4. `pipeline-service` consumes and routes to downstream analytics/audit consumers.

---

### 5. Domain Services vs. Application Services

```mermaid
flowchart TD
    subgraph Presentation["Presentation Layer (Controller / Kafka Listener)"]
        API["AccountController / Kafka Consumer"]
    end

    subgraph AppLayer["Application Layer (Orchestration)"]
        AS["TransferApplicationService<br/>- Transaction boundaries (@Transactional)<br/>- Security checks<br/>- Loads Aggregates from Repositories"]
    end

    subgraph DomainLayer["Domain Layer (Pure Business Logic)"]
        DS["FundTransferDomainService<br/>(Rules involving multiple Accounts)"]
        AR1["From Account (Aggregate)"]
        AR2["To Account (Aggregate)"]
    end

    API --> AS
    AS --> DS
    DS --> AR1
    DS --> AR2
```

* **Domain Service:** Holds core business rules that span across multiple Aggregates.
  ```java
  public class FundTransferDomainService {
      public void transfer(Account from, Account to, Money amount) {
          from.debit(amount);
          to.credit(amount);
      }
  }
  ```
* **Application Service:** Coordinates use cases, manages database transactions (`@Transactional`), authentication, and notifications:
  ```java
  @Service
  @RequiredArgsConstructor
  public class TransferApplicationService {
      private final AccountRepository accountRepo;
      private final FundTransferDomainService transferDomainService;
      private final KafkaTemplate<String, Object> kafkaTemplate;

      @Transactional
      public void executeTransfer(TransferCommand cmd) {
          Account from = accountRepo.findById(cmd.fromId()).orElseThrow();
          Account to = accountRepo.findById(cmd.toId()).orElseThrow();

          transferDomainService.transfer(from, to, cmd.amount());

          accountRepo.save(from);
          accountRepo.save(to);

          kafkaTemplate.send("bank.transfers", new MoneyTransferredEvent(...));
      }
  }
  ```

---

### 6. Factories
* **Definition:** Used when constructing an Aggregate Root is complex (e.g., verifying initial state invariants, calculating introductory credit limits, or reconstructing from database records).

```java
@Component
public class AccountFactory {
    public Account createCheckingAccount(CustomerId customerId, Money initialDeposit) {
        if (initialDeposit.isLessThan(new Money(BigDecimal.valueOf(50), Currency.USD))) {
            throw new MinimumDepositException("Minimum opening deposit is $50");
        }
        return new Account(AccountId.generate(), customerId, initialDeposit, AccountStatus.ACTIVE);
    }
}
```

---

### 7. Dependency Injection (DI)
* **Definition:** Ensuring that high-level domain modules do not import low-level infrastructure (like database libraries, HTTP clients, or Kafka drivers). Instead, the domain defines interfaces, and Spring injects implementations at runtime.

---

### 8. Architectural Layers (Clean / Hexagonal Architecture)

DDD organizes code into distinct architectural rings:

```mermaid
flowchart TD
    subgraph Infrastructure["Infrastructure Layer (Outer)"]
        DB["PostgreSQL / Oracle / JPA"]
        KAFKA["Kafka Inbound / Outbound Adapters"]
        REST["FeignClient / RestTemplate"]
    end

    subgraph Application["Application Layer (Middle)"]
        USECASE["Command Handlers / Application Services"]
        DTO["Request / Response DTOs"]
    end

    subgraph Domain["Domain Layer (Core - Zero Framework Imports)"]
        AGGS["Aggregates / Entities"]
        VOS["Value Objects"]
        INTERF["Repository Interfaces"]
        RULES["Domain Services"]
    end

    Infrastructure --> Application
    Application --> Domain
```

#### Golden Rule:
The **Domain Layer** must have **zero imports** from Spring Boot, Kafka, Hibernate, or SQL libraries. It should be 100% pure Java.

---

### 9. Modules (Package by Feature / Component)

Instead of dumping files into technical folders (`/controllers`, `/services`, `/repositories`), organize your project by **business component**:

```text
microservices/account-service/
└── src/main/java/co/istad/dara/account/
    │
    ├── domain/                          <-- Pure Business (Zero Frameworks)
    │   ├── model/
    │   │   ├── Account.java             (Aggregate Root)
    │   │   ├── AccountId.java           (Value Object)
    │   │   ├── Money.java               (Value Object)
    │   │   └── Transaction.java         (Internal Entity)
    │   ├── repository/
    │   │   └── AccountRepository.java   (Interface only)
    │   ├── service/
    │   │   └── FundTransferDomainService.java
    │   └── event/
    │       └── MoneyTransferredEvent.java
    │
    ├── application/                     <-- Orchestration & Use Cases
    │   ├── TransferApplicationService.java
    │   └── dto/
    │       ├── TransferRequest.java
    │       └── AccountResponse.java
    │
    └── infrastructure/                  <-- Frameworks & Databases
        ├── persistence/
        │   ├── AccountJpaEntity.java
        │   └── AccountRepositoryImpl.java
        ├── messaging/
        │   └── KafkaTransferProducer.java
        └── web/
            └── AccountController.java
```

---

## Summary Matrix

| Concept | Scope | Primary Purpose | Real Project Example |
| :--- | :--- | :--- | :--- |
| **Domain** | Strategic | High-level problem space | Banking & Financial Systems |
| **Core Domain** | Strategic | Primary revenue driver & secret sauce | Real-time Ledger & CDC Pipeline |
| **Generic Subdomain** | Strategic | Standard off-the-shelf system | IAM / Keycloak (`iam-service`) |
| **Bounded Context** | Strategic | Linguistic & architectural boundary | `account-service`, `pipeline-service` |
| **Ubiquitous Language** | Strategic | Shared vocabulary between devs & bankers | `LedgerPosting`, `RECID`, `Tombstone` |
| **Context Map** | Strategic | Communication contract between services | Kafka Avro Schemas & REST APIs |
| **Aggregate Root** | Tactical | Guard of transactional consistency | `Account` enforcing `balance >= 0` |
| **Entity** | Tactical | Object defined by unique persistent ID | `Account` (`accountId`) |
| **Value Object** | Tactical | Immutable object defined by attributes | `Money(amount, currency)` |
| **Repository** | Tactical | Simulated in-memory storage for Aggregates | `AccountRepository` |
| **Domain Event** | Tactical | Notification that a business fact occurred | `AccountDebitedEvent` to Kafka |
| **Domain Service** | Tactical | Logic spanning multiple Aggregates | `FundTransferDomainService` |
| **Clean Layers** | Tactical | Keeps domain logic free of framework code | Hexagonal / Onion Architecture |
