package dara.istad.co.account_query_service.message.config;

import lombok.extern.slf4j.Slf4j;
import org.axonframework.config.EventProcessingConfigurer;
import org.axonframework.extensions.kafka.eventhandling.consumer.subscribable.SubscribableKafkaMessageSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;

/**
 * =========================================================================================
 * AXON EVENT PROCESSOR BINDING CONFIGURATION
 * =========================================================================================
 *
 * Purpose:
 * This class acts as the "Plumber".
 * It connects the Kafka Message Source (built in AxonKafkaConfig) to the specific
 * Axon Event Processor group ("account-group") where your @EventHandler listeners live.
 *
 * Without this class:
 * Axon would only listen to local in-memory events and would completely ignore Kafka!
 */
@Configuration
@Slf4j
public class AccountQueryEventProcessorConfig {
    /**
     * Configures Axon's Event Processor to consume events directly from Kafka.
     *
     * Why @Autowired is on this method:
     * This is "Method Injection". When Spring Boot starts up, it automatically calls
     * this method and passes in the required Axon configurer and the Kafka source bean.
     *
     * @param eventProcessingConfigurer        Axon's central registry for configuring event processors.
     * @param accountQueryKafkaMessageSource   The Kafka receiver bean created in AxonKafkaConfig.
     */
    @Autowired
    public void configureKafkaEventProcessor(
            EventProcessingConfigurer eventProcessingConfigurer,
            SubscribableKafkaMessageSource<String, byte[]> accountQueryKafkaMessageSource
    ) {
        log.info("Configuring Subscribing Kafka Event Processor for processing group: {}", AxonKafkaConfig.PROCESSOR_NAME);
        // Tells Axon:
        // "For any @EventHandler annotated with @ProcessingGroup('account-group'),
        //  create a Subscribing Event Processor that gets its events from Kafka (accountQueryKafkaMessageSource)!"
        eventProcessingConfigurer.registerSubscribingEventProcessor(
                AxonKafkaConfig.PROCESSOR_NAME,                      // Targets "account-group"
                configuration -> accountQueryKafkaMessageSource      // Supplies the Kafka source
        );
    }
}