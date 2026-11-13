package dara.istad.co.account_query_service;


import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

// In Spring Boot, @Configuration marks a class as a Bean Factory (a Blueprint).
// When configuring 3rd-party libraries (Kafka, Security, Axon, AWS SDK) where you need to write custom .builder() methods and @Bean definitions.
@Configuration
@ConfigurationProperties(prefix = "spring.datasource")
@Getter
@Setter
@NoArgsConstructor
// we configure datasource it let automatically load value from application.yaml to properties , that similar to @value
// and get this Bean that stored loaded value to use
public class DataSourceProperties {
    private String driverClassName;
    private String url;
    private String username;
    private String password;
}
