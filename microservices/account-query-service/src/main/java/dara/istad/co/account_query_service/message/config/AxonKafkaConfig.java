package dara.istad.co.account_query_service.message.config;

import lombok.extern.slf4j.Slf4j;
import org.axonframework.config.EventProcessingConfigurer;
import org.axonframework.eventhandling.EventMessage;
import org.axonframework.extensions.kafka.eventhandling.KafkaMessageConverter;
import org.axonframework.extensions.kafka.eventhandling.consumer.ConsumerFactory;
import org.axonframework.extensions.kafka.eventhandling.consumer.Fetcher;
import org.axonframework.extensions.kafka.eventhandling.consumer.subscribable.SubscribableKafkaMessageSource;
import org.axonframework.serialization.Serializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Collections;

/**
 * =========================================================================================
 * AXON KAFKA MESSAGE SOURCE CONFIGURATION
 * =========================================================================================
 *
 * Purpose:
 * This class builds the "Receiver Pipe" that connects Apache Kafka to Axon Framework.
 * It listens to the Kafka topic, converts raw incoming binary bytes into Axon Event objects,
 * and feeds them to the Event Processors so your @EventHandler listeners can update the read database.
 */
@Configuration
@Slf4j
public class AxonKafkaConfig {
    /**
     * The unique identifier for both:
     * 1. The Kafka Consumer Group ID (used by Kafka to track message offsets and balance partitions).
     * 2. The Axon Processing Group Name (used by @ProcessingGroup to bind listeners).
     */
    public static final String PROCESSOR_NAME = "account-group";
    /**
     * Builds and registers the SubscribableKafkaMessageSource Bean.
     *
     * @param serializer             Deserializes JSON bytes into Java Event classes (Jackson).
     * @param consumerFactory        Manages real Kafka TCP connections using properties from application.yaml.
     * @param fetcher                Background polling worker that pulls records from the Kafka socket buffer.
     * @param kafkaMessageConverter  Extracts Kafka headers (event ID, timestamp, aggregate ID) into Axon EventMessage.
     * @param defaultTopic           The Kafka topic name injected from application.yaml (Axon.AccountCQRS.Events).
     * @return A ready-to-run reactive Kafka message source for Axon.
     */
    @Bean
    public SubscribableKafkaMessageSource<String, byte[]> accountQueryKafkaMessageSource(
            Serializer serializer,
            ConsumerFactory<String, byte[]> consumerFactory,
            Fetcher<String, byte[], EventMessage<?>> fetcher,
            KafkaMessageConverter<String, byte[]> kafkaMessageConverter,
            @Value("${axon.kafka.default-topic:Axon.AccountCQRS.Events}") String defaultTopic
    ) {
        log.info("Creating subscribing Kafka message source for processor: {}", PROCESSOR_NAME);
        return SubscribableKafkaMessageSource.<String, byte[]>builder()
                // 1. Assign consumer group ID for Kafka cluster coordination & offset tracking
                .groupId(PROCESSOR_NAME)
                // 2. Subscribe to the specific Kafka topic containing account events
                .topics(Collections.singletonList(defaultTopic))
                // 3. Serializer to convert message payload bytes into Java objects
                .serializer(serializer)
                // 4. Connection factory using application.yaml bootstrap-servers & security settings
                .consumerFactory(consumerFactory)
                // 5. Fetching engine to poll messages from Kafka
                .fetcher(fetcher)
                // 6. Converter to transform Kafka ConsumerRecord -> Axon EventMessage
                .messageConverter(kafkaMessageConverter)
                // 7. Number of consumer threads per application pod (1 is standard for low/medium load)
                .consumerCount(1)
                // 8. Automatically begin listening to Kafka as soon as Spring Boot finishes booting
                .autoStart()
                .build();
    }
}

/*
                          "account-group"
                     (Defined in AxonKafkaConfig)
                                  │
      ┌───────────────────────────┼───────────────────────────┐
      ▼                           ▼                           ▼
[ AxonKafkaConfig ]   [ EventProcessorConfig ]    [ AccountAxonKafkaListener ]
.groupId(PROCESSOR_NAME)  registerSubscribing...      @ProcessingGroup("account-group")
      │                           │                           │
Tells Kafka:              Tells Axon:                 Tells Axon:
"Register this pod as     "Attach Kafka to the        "This listener belongs to
part of consumer group    processor named             the group named
'account-group'"          'account-group'"            'account-group'"
 */