//package co.istad.dara.pipeline_service.controller;
//
//import co.istad.dara.pipeline_service.service.AccountService;
//import lombok.RequiredArgsConstructor;
//import lombok.extern.slf4j.Slf4j;
//import org.springframework.web.bind.annotation.GetMapping;
//import org.springframework.web.bind.annotation.RequestMapping;
//import org.springframework.web.bind.annotation.RestController;
//
//import java.util.Map;
//
//@Slf4j
//@RestController
//@RequestMapping("/client/accounts")
//@RequiredArgsConstructor
//public class AccountController {
//    private final AccountService accountService;
//
//    @GetMapping("/secured")
//    public Map<String, Object> getAllAccounts(){
//        log.info("Received request to get all accounts");
//        return accountService.getAllAccounts();
//    }
//}

package co.istad.dara.pipeline_service.controller;

import co.istad.dara.pipeline_service.client.AccountClient;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/client/accounts")
//@RequiredArgsConstructor
public class AccountController {

    // way 1 to set circuitBreaker
    private final AccountClient accountClient;
    // =========================================================================
    // WAY 1: Programmatic CircuitBreaker via CircuitBreakerRegistry
    // -------------------------------------------------------------------------
    // 1. Spring injects CircuitBreakerRegistry:
    //    Because you have the dependency 'resilience4j-spring-boot3' (or 'resilience4j-circuitbreaker')
    //    in your pom.xml, Spring Boot automatically creates a bean called CircuitBreakerRegistry.
    //
    // 2. The Registry creates/fetches the CircuitBreaker instance:
    //    When you call:
    //        circuitBreakerRegistry.circuitBreaker("accountService");
    //
    //    The registry looks in your application.yml for any settings defined under:
    //        resilience4j:
    //          circuitbreaker:
    //            instances:
    //              accountService:
    //                slidingWindowSize: 10
    //                failureRateThreshold: 50
    //                ...
    //
    //    If found, it applies those custom settings.
    //    If not found, it builds the CircuitBreaker with default fallback settings.
    // =========================================================================

    private final io.github.resilience4j.circuitbreaker.CircuitBreaker circuitBreaker;

    public AccountController (AccountClient accountClient, CircuitBreakerRegistry circuitBreakerRegistry){
            this.accountClient = accountClient;
            circuitBreaker = circuitBreakerRegistry.circuitBreaker("accountService");
    }


    @GetMapping("/secured")
    public Map<String, Object> getSecuredData() {
        log.debug("getSecuredData");
        //return accountClient.getSecuredData();
//        throw new RuntimeException("internal error"); # make testing as error

        try {
            return circuitBreaker.executeSupplier(accountClient::getAllAccounts);
        } catch (CallNotPermittedException e) {
            return Map.of("data", e.getMessage());
        } catch (Exception e) {
            System.out.println("Error" + e.getMessage());
            return Map.of("data", e.getMessage());
        }
    }

    // way 2 to set circuitBreaker

///*    // =========================================================================
//    // RESILIENCE4J CIRCUIT BREAKER & FALLBACK PATTERN
//    // -------------------------------------------------------------------------
//    // Purpose:
//    // Prevents cascading failures when the downstream 'account-service' is offline,
//    // slow, or throwing errors.
//    //
//    // How It Works:
//    // 1. Normal State:
//    //    - Calls 'accountClient.getAllAccounts()' over the network via Eureka/Gateway.
//    //
//    // 2. Failure State (Downstream Service Down / Timeout / 503):
//    //    - Instead of propagating a crash to the caller, Resilience4j intercepts
//    //      the exception and automatically executes 'accountFallback(Exception e)'.
//    //
//    // Rules for Fallback Methods in Resilience4j:
//    //    a) Return type MUST match the main method: Map<String, Object>
//    //    b) Must accept the same method parameters plus the Exception (or Throwable) as the final argument.
//    // =========================================================================
//
// */
//
//    @GetMapping("/secured")
//    @CircuitBreaker(name = "accountService", fallbackMethod = "accountFallback")
//    public Map<String, Object> getAllAccounts(){
//        log.info("Calling account service...");
//        return accountClient.getAllAccounts();
//    }
//
//    /**
//     * Emergency fallback method executed automatically when 'accountService' fails.
//     * Returns a graceful, structured error response instead of an uncaught exception.
//     */
//
//    public Map<String, Object> accountFallback(Exception e) {
//        log.error("Circuit breaker activated! Error: {}", e.getMessage());
//        return Map.of(
//                "message", "Account service is currently unavailable. Please try again later.",
//                "status", "FALLBACK",
//                "error", e.getClass().getSimpleName(),
//                "timestamp", System.currentTimeMillis()
//        );
//    }
}