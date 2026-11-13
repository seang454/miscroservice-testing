package co.istad.dara.pipeline_service.config;

import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

@Configuration
public class WebClientBuilderConfig {

    // NOTE:
    // If annotated with @LoadBalanced -> Base URL MUST use Eureka service name (e.g. http://account)
    // If NOT annotated with @LoadBalanced -> Base URL MUST use host:port (e.g. http://localhost:20261)
    // Passing 'localhost:port' with @LoadBalanced causes '503 Service Unavailable' because
    // Spring searches Eureka for a service literally called 'LOCALHOST'.
    //** we can also create webClient
    @Bean
    @LoadBalanced
    public WebClient.Builder loadBalanceWebClientBuilder () {
        return WebClient.builder();
    }
}
