package co.istad.dara.pipeline_service.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.*;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;

@Configuration
@RequiredArgsConstructor
public class OAuth2AuthorizedClientManagerConfig {

    // it is created by we configure Client  in application.yaml
    private final ClientRegistrationRepository clientRegistrationRepository;
    private final OAuth2AuthorizedClientService oAuth2AuthorizedClientService;

    @Bean
    public OAuth2AuthorizedClientManager oAuth2AuthorizedClientManager() {

        // we build clientCredential cuz it is the machine-to-machine communication
        OAuth2AuthorizedClientProvider provider = OAuth2AuthorizedClientProviderBuilder.builder()
                .clientCredentials()
                .build();

        AuthorizedClientServiceOAuth2AuthorizedClientManager manager = new AuthorizedClientServiceOAuth2AuthorizedClientManager(
                clientRegistrationRepository,
                oAuth2AuthorizedClientService
        );

        manager.setAuthorizedClientProvider(provider);

        return manager;
    }

}
/*
    *This Bean configuration is used When your backend microservice (e.g. account-service) needs to call another microservice (e.g. customer-service), it cannot make the call without a valid Bearer token, because the endpoint is protected by Spring Security!
    * Without this configuration (The Manual Painful Way ❌):
        Every time your service makes an HTTP call, you would have to manually:
        Write a POST request to http://localhost:9090/oauth2/token.
        Send client_id, client_secret, and grant_type=client_credentials.
        Parse the JSON response to grab access_token.
        Add Authorization: Bearer <token> to your HTTP call.
        Track expiration time and write code to get a new token before it expires.
    * With this configuration (The Automatic Spring Way ✅):
        OAuth2AuthorizedClientManager does all of that for you automatically!

        It contacts http://localhost:9090 using the client_credentials grant type.
        It fetches the token and caches it in memory.
        It checks: "Is the token still valid?" If yes, it reuses it.
        When the token expires, it automatically asks :9090 for a fresh one.
* */
