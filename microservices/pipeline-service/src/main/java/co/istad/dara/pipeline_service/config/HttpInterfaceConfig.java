package co.istad.dara.pipeline_service.config;

import co.istad.dara.pipeline_service.client.AccountClient;
import co.istad.dara.pipeline_service.client.JsonPlaceholderClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class HttpInterfaceConfig {

    // For request by hostname
    @Bean
    public JsonPlaceholderClient JsonPlaceholderService(HttpInterfaceFactory factory) {
        return factory.createNormalClient("https://jsonplaceholder.typicode.com", JsonPlaceholderClient.class);
    }

    // For request by loadbalance
    /*
    1. You call: http://account/api/v1/accounts
                     │
                     ▼
    2. Spring Cloud LoadBalancer intercepts the name "account"
                     │
                     ▼
    3. Asks Eureka Server (:8761):
       "Hey Eureka, where is the service named 'account' running right now?"
                     │
                     ▼
    4. Eureka checks its registry and replies:
       "I have 'account' running on 192.168.1.15:8082 (Instance 1)
        and 192.168.1.16:8083 (Instance 2)!"
                     │
                     ▼
    5. LoadBalancer picks one and replaces the URL:
       http://192.168.1.15:8082/api/v1/accounts
    * */
    @Bean
    public AccountClient accountClientService(HttpInterfaceFactory factory){
        return factory.createLoadBalanedClient("http://account", AccountClient.class);
    }
}

// how to pass BaseURL having loadBalance vs without loadBalance
/*
*
    // =========================================================================
    // REST CLIENT / LOAD BALANCER URL RULES:
    // -------------------------------------------------------------------------
    // 1. WITH @LoadBalanced:
    //    - Spring Cloud LoadBalancer intercepts all requests.
    //    - The hostname is treated strictly as a Eureka Service Discovery Name.
    //    - Works:   http://account/api/...          (Eureka looks up service 'ACCOUNT')
    //    - FAILS:   http://localhost:20261/api/...  (Fails with 503! Eureka searches
    //                                                for a service named 'LOCALHOST')
    //
    // 2. WITHOUT @LoadBalanced (Normal Builder):
    //    - Standard HTTP client without Eureka service resolution.
    //    - Works:   http://localhost:20261/api/...  (Direct IP/Port connection)
    //    - Works:   http://192.168.1.5:20261/api/...
    //    - FAILS:   http://account/api/...          (UnknownHostException)
    // =========================================================================
* */

