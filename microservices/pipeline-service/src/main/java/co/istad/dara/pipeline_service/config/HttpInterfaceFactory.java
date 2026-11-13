package co.istad.dara.pipeline_service.config;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.web.reactive.function.client.ServletOAuth2AuthorizedClientExchangeFilterFunction;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.support.WebClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

@Component
@RequiredArgsConstructor
public class HttpInterfaceFactory {
    // we inject this bean cuz we have already configured this bean in OAuth2AuthorizedClientManagerConfig file
    private final OAuth2AuthorizedClientManager oAuth2AuthorizedClientManager;

    // we inject this created bean from "WebClientBuilderConfig file"
    private final WebClient.Builder loadBalanceWebClientBuilder;
    @Value("${spring.security.oauth2.client.registration.itp-standard.provider}")
    String clientRegistrationId; // this id must be the same as we configure in application.yaml "itp-standard"


    // do not use loadBalance
    public <T> T createNormalClient(String baseUrl, Class<T> interfaceClass){
                WebClient webClient = WebClient.builder()
                .baseUrl(baseUrl)
                .build();

                return createClient(webClient, interfaceClass);
    }

    public <T> T createLoadBalanedClient(String baseUrl, Class<T> interfaceClass) {

        // Config to know client credentials
        var oauth2 = new ServletOAuth2AuthorizedClientExchangeFilterFunction(
        oAuth2AuthorizedClientManager
        );
        oauth2.setDefaultClientRegistrationId(clientRegistrationId);

        // For client hostname , that we do not using loadBalance like we type this URL "http://localhost:20261/api/"
//        WebClient webClient = WebClient.builder()
//                .baseUrl(baseUrl)
//                .apply(oauth2.oauth2Configuration())
//                .build();

        // For client loadbalance
        WebClient webClient = loadBalanceWebClientBuilder
                .baseUrl(baseUrl)
                .apply(oauth2.oauth2Configuration())
                .build();
        return createClient(webClient, interfaceClass);
    }

    public <T> T createClient(WebClient webClient, Class<T> interfaceClass) {
        HttpServiceProxyFactory factory = HttpServiceProxyFactory
                .builderFor(WebClientAdapter.create(webClient))
                .build();
        return factory.createClient(interfaceClass);
    }
}
