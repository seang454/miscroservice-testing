# Developer Cheat Sheet: Identifying Reactive vs. Non-Reactive in Java & Spring Boot

This guide provides a rapid reference to instantly recognize whether a Java class, interface, repository, or controller belongs to the **Reactive Stack** (Spring WebFlux, Project Reactor, R2DBC) or the **Non-Reactive / Imperative Stack** (Spring MVC, JPA / Hibernate, JDBC, Servlet API) simply by reading its **`import` statements**.

---

## 1. The 3-Second Quick Rule of Thumb

When opening any Java file, scan the top 15 lines of imports:

```text
┌─────────────────────────────────────────────────────────────────────────────────┐
│  🟢 If you see:                                                                 │
│     • import reactor.core.publisher.Mono;                                       │
│     • import reactor.core.publisher.Flux;                                       │
│     • import org.springframework.data.r2dbc...                                  │
│     • import org.springframework.web.reactive...                                │
│     ➔ 100% REACTIVE STACK (Non-blocking, Event-Loop, Netty)                     │
├─────────────────────────────────────────────────────────────────────────────────┤
│  🔴 If you see:                                                                 │
│     • import jakarta.persistence.* (@Entity, @ManyToOne, @Table)                │
│     • import jakarta.servlet.* (HttpServletRequest, Filter)                     │
│     • import org.springframework.data.jpa.repository.JpaRepository;             │
│     • import org.springframework.web.servlet...                                 │
│     ➔ 100% NON-REACTIVE / IMPERATIVE STACK (Blocking, Thread-per-request)       │
└─────────────────────────────────────────────────────────────────────────────────┘
```

---

## 2. Layer-by-Layer Import Breakdown

### 2.1 Core Return Types & Publishers

The method return types in your controllers and services immediately reveal the architecture:

| Architectural Layer | 🟢 Reactive Import (Asynchronous Streams) | 🔴 Non-Reactive Import (Standard Java) |
| :--- | :--- | :--- |
| **Single Value** | `import reactor.core.publisher.Mono;`<br>*(Emits 0 or 1 item)* | Standard Object: `User`, `Account`, `String`, `Integer` |
| **Multiple Values** | `import reactor.core.publisher.Flux;`<br>*(Emits 0 to N items / Infinite stream)* | `import java.util.List;`<br>`import java.util.Set;` |
| **Optional / Nullable** | Handled natively by `Mono.empty()` | `import java.util.Optional;` |
| **Reactive Standard** | `import org.reactivestreams.Publisher;`<br>`import org.reactivestreams.Subscriber;` | `import java.util.concurrent.CompletableFuture;`<br>*(Async, but not a reactive stream)* |
| **Alternative Reactive Libraries** | `import io.reactivex.rxjava3.core.Observable;`<br>`import io.smallrye.mutiny.Uni;` | None |

---

### 2.2 Persistence & Database Access (R2DBC vs. JPA / Hibernate)

This is the most critical distinction in your microservices (e.g., `account-query-service` vs. `account-service`):

| Feature | 🟢 Reactive Database (R2DBC) | 🔴 Non-Reactive Database (JPA / JDBC) |
| :--- | :--- | :--- |
| **Repository Interface** | `import org.springframework.data.r2dbc.repository.R2dbcRepository;`<br>`import org.springframework.data.repository.reactive.ReactiveCrudRepository;` | `import org.springframework.data.jpa.repository.JpaRepository;`<br>`import org.springframework.data.repository.CrudRepository;` |
| **Table Annotation** | `import org.springframework.data.relational.core.mapping.Table;`<br>*(Spring Data Relational)* | `import jakarta.persistence.Table;`<br>*(Jakarta / Hibernate)* |
| **Primary Key Annotation** | `import org.springframework.data.annotation.Id;` | `import jakarta.persistence.Id;`<br>`import jakarta.persistence.GeneratedValue;` |
| **Entity Annotation** | ❌ **None!** (R2DBC entities do not use `@Entity`) | `import jakarta.persistence.Entity;` |
| **Relationships** | ❌ **Does NOT exist!**<br>*(R2DBC does not support ORM relationship proxies)* | `import jakarta.persistence.ManyToOne;`<br>`import jakarta.persistence.OneToMany;`<br>`import jakarta.persistence.JoinColumn;`<br>`import jakarta.persistence.ManyToMany;` |
| **Database Operations Client** | `import org.springframework.r2dbc.core.DatabaseClient;`<br>`import io.r2dbc.spi.ConnectionFactory;` | `import jakarta.persistence.EntityManager;`<br>`import org.springframework.jdbc.core.JdbcTemplate;`<br>`import javax.sql.DataSource;` |
| **Transactional Annotation** | `import org.springframework.transaction.annotation.Transactional;`<br>*(Works with `ReactiveTransactionManager`)* | `import org.springframework.transaction.annotation.Transactional;`<br>*(Works with `JpaTransactionManager`)* |

---

### 2.3 Web & Controller Layer (Spring WebFlux vs. Spring MVC)

| Feature | 🟢 Reactive Web (Spring WebFlux) | 🔴 Non-Reactive Web (Spring MVC / Servlet) |
| :--- | :--- | :--- |
| **Package Namespace** | `org.springframework.web.reactive...` | `org.springframework.web.servlet...` |
| **HTTP Request Object** | `import org.springframework.http.server.reactive.ServerHttpRequest;`<br>`import org.springframework.web.server.ServerWebExchange;` | `import jakarta.servlet.http.HttpServletRequest;`<br>*(or `javax.servlet.http.HttpServletRequest`)* |
| **HTTP Response Object** | `import org.springframework.http.server.reactive.ServerHttpResponse;` | `import jakarta.servlet.http.HttpServletResponse;` |
| **Web Filter** | `import org.springframework.web.server.WebFilter;`<br>`import org.springframework.web.server.WebFilterChain;` | `import jakarta.servlet.Filter;`<br>`import jakarta.servlet.FilterChain;`<br>`import org.springframework.web.filter.OncePerRequestFilter;` |
| **Functional Endpoints** | `import org.springframework.web.reactive.function.server.RouterFunction;`<br>`import org.springframework.web.reactive.function.server.ServerResponse;` | `import org.springframework.web.servlet.function.RouterFunction;`<br>`import org.springframework.web.servlet.function.ServerResponse;` |
| **Server Sent Events (SSE)** | `import org.springframework.http.codec.ServerSentEvent;` | `import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;` |

---

### 2.4 HTTP Clients (Calling Other Microservices)

| Client Type | 🟢 Reactive Client | 🔴 Non-Reactive Client |
| :--- | :--- | :--- |
| **Spring Modern Client** | `import org.springframework.web.reactive.function.client.WebClient;` | `import org.springframework.web.client.RestClient;`<br>*(Spring 6 synchronous client)* |
| **Spring Legacy Client** | None | `import org.springframework.web.client.RestTemplate;` |
| **Declarative Feign Client** | `import reactivefeign.spring.config.EnableReactiveFeignClients;` | `import org.springframework.cloud.openfeign.FeignClient;` |

---

### 2.5 Security Configuration (`SecurityConfig.java`)

Notice the explicit keyword **`Server...`** in Reactive Security classes:

| Feature | 🟢 Reactive Security (WebFlux) | 🔴 Non-Reactive Security (Spring MVC) |
| :--- | :--- | :--- |
| **HTTP Security Builder** | `import org.springframework.security.config.web.server.ServerHttpSecurity;` | `import org.springframework.security.config.annotation.web.builders.HttpSecurity;` |
| **Filter Chain Bean** | `import org.springframework.security.web.server.SecurityWebFilterChain;` | `import org.springframework.security.web.SecurityFilterChain;` |
| **Authentication Manager** | `import org.springframework.security.authentication.ReactiveAuthenticationManager;` | `import org.springframework.security.authentication.AuthenticationManager;` |
| **User Details Service** | `import org.springframework.security.core.userdetails.ReactiveUserDetailsService;` | `import org.springframework.security.core.userdetails.UserDetailsService;` |
| **Security Context Holder** | `import org.springframework.security.core.context.ReactiveSecurityContextHolder;` | `import org.springframework.security.core.context.SecurityContextHolder;` |

---

### 2.6 Testing Frameworks

| Testing Tool | 🟢 Reactive Testing | 🔴 Non-Reactive Testing |
| :--- | :--- | :--- |
| **Stream Verification** | `import reactor.test.StepVerifier;` | None |
| **Web Endpoint Testing** | `import org.springframework.test.web.reactive.server.WebTestClient;` | `import org.springframework.test.web.servlet.MockMvc;` |

---

## 3. Side-by-Side Code Comparison

### Example 1: The Entity Class

#### 🟢 Reactive Entity (`account-query-service` / R2DBC):
```java
package dara.istad.co.account_query_service.dataaccess.entity;

// ✅ REACTIVE IMPORTS:
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Transient;
import org.springframework.data.domain.Persistable;
import org.springframework.data.relational.core.mapping.Table;

import java.math.BigDecimal;
import java.util.UUID;

@Table(name = "accounts") // <-- Spring Data Relational, NOT jakarta.persistence!
public class AccountEntity implements Persistable<UUID> {

    @Id
    private UUID accountId;

    private String accountNumber;
    private BigDecimal balance;

    // NO @ManyToOne! Denormalized code stored directly:
    private String accountTypeCode; 
}
```

#### 🔴 Non-Reactive Entity (`account-service` / JPA):
```java
package co.istad.dara.account_service.dataaccess.entity;

// ❌ NON-REACTIVE / JPA IMPORTS:
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.JoinColumn;

import java.math.BigDecimal;
import java.util.UUID;

@Entity                   // <-- Jakarta Persistence
@Table(name = "accounts") // <-- Jakarta Persistence
public class AccountEntity {

    @Id
    private UUID accountId;

    private String accountNumber;
    private BigDecimal balance;

    // Rich ORM Relationship:
    @ManyToOne
    @JoinColumn(name = "account_type_id")
    private AccountTypeEntity accountType;
}
```

---

### Example 2: The Controller Class

#### 🟢 Reactive Controller (WebFlux):
```java
// ✅ REACTIVE IMPORTS:
import reactor.core.publisher.Mono;
import reactor.core.publisher.Flux;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AccountQueryController {

    @GetMapping("/accounts")
    public Flux<AccountResponse> getAllAccounts() { // <-- Emits stream asynchronously
        return accountService.findAll();
    }

    @GetMapping("/accounts/{id}")
    public Mono<AccountResponse> getAccountById(@PathVariable UUID id) { // <-- 0 or 1 item
        return accountService.findById(id);
    }
}
```

#### 🔴 Non-Reactive Controller (Spring MVC):
```java
// ❌ NON-REACTIVE IMPORTS:
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AccountCommandController {

    @GetMapping("/accounts")
    public List<AccountResponse> getAllAccounts() { // <-- Blocks thread until all rows return
        return accountService.findAll();
    }

    @GetMapping("/accounts/{id}")
    public AccountResponse getAccountById(@PathVariable UUID id) { // <-- Synchronous return
        return accountService.findById(id);
    }
}
```

---

## 4. The Dangerous "Mixing" Traps to Avoid

### Trap 1: Accidentally Importing `jakarta.persistence.Table` in an R2DBC Entity
* **The Symptom:** Your reactive entity is not recognized by Spring Data R2DBC, or queries fail to find table mappings.
* **The Fix:** Ensure your entity uses `import org.springframework.data.relational.core.mapping.Table;`, NOT `import jakarta.persistence.Table;`.

### Trap 2: Calling `.block()` inside a WebFlux or R2DBC stream
* **The Symptom:** `IllegalStateException: block()/blockFirst()/blockLast() are blocking, which is not supported in thread reactor-http-nio-X`.
* **The Fix:** Never block the event loop thread! Use `.flatMap()`, `.map()`, or return the `Mono`/`Flux` directly.

### Trap 3: Using `HttpServletRequest` inside a Reactive WebFilter
* **The Symptom:** Compilation fails or `ClassNotFoundException`.
* **The Fix:** Use `ServerWebExchange` and `ServerHttpRequest` instead of Servlet APIs.
