package co.istad.dara.pipeline_service.client;


import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

import java.util.List;
import java.util.Map;

/**
 * =========================================================================
 * Declarative HTTP Interface: Inter-Service Communication
 * -------------------------------------------------------------------------
 * Target Service : account-service (via Gateway / direct URI)
 * Base Path      : /api/v1/accounts
 *
 * How Communication Works:
 * - When accountClient.getAllAccounts() is called, Spring's dynamic proxy
 *   translates it into an HTTP network request:
 *      GET {base-url}/api/v1/accounts
 *      Note we defind this base like this in "HttpInterfaceFactory":
 *           * RestClient restClient = restClientBuilder
 *                 .baseUrl("http://localhost:9999" or baseURL) // 👈 🌟 HERE IS {base-url}!
 *                 .build();
 *
 * Method Name Matching Rule:
 * - The Java method name ('getAllAccounts') DOES NOT need to match the method
 *   name in AccountController on account-service!
 * - HTTP communication only cares about:
 *      1. HTTP Method (GET) -> must match @GetMapping
 *      2. Path (/api/v1/accounts) -> must match @RequestMapping
 *      3. Request/Response body JSON structure
 * =========================================================================
 */

@HttpExchange("/api/v1/accounts")
public interface AccountClient {

    // this will get called to @HttpExchange("/api/v1/accounts") on service acccount
    @GetExchange
    Map<String,Object> getAllAccounts ();
}
