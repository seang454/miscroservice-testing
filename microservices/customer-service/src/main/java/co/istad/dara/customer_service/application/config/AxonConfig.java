package co.istad.dara.customer_service.application.config;

import org.axonframework.common.jpa.EntityManagerProvider;
import org.axonframework.common.transaction.TransactionManager;
import org.axonframework.config.ConfigurerModule;
import org.axonframework.eventhandling.deadletter.jpa.JpaSequencedDeadLetterQueue;
import org.axonframework.eventsourcing.EventCountSnapshotTriggerDefinition;
import org.axonframework.eventsourcing.SnapshotTriggerDefinition;
import org.axonframework.eventsourcing.Snapshotter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AxonConfig {

    /**
     * 1. AGGREGATE SNAPSHOTTING TRIGGER
     * -------------------------------------------------------------------------------------
     * Purpose: Performance optimization for Event Sourced Aggregates.
     *
     * How it works:
     * - In Event Sourcing, loading an aggregate means replaying ALL its past events from
     *   the 'domain_event_entry' table. If an aggregate has 1,000 events, replaying takes time.
     * - This bean tells Axon to take a "snapshot" (save a serialized freeze of the aggregate's
     *   current state into 'snapshot_event_entry') every 5 events.
     * - When loading next time, Axon loads the latest snapshot directly and only replays the
     *   few events that occurred after it, dramatically speeding up command execution.
     */

    @Bean
    public SnapshotTriggerDefinition customerSnapshotTriggerDefinition(Snapshotter snapshotter) {
        return new EventCountSnapshotTriggerDefinition(snapshotter, 5);
    }

    /**
     * 2. DEAD LETTER QUEUE (DLQ) STORAGE
     * -------------------------------------------------------------------------------------
     * Purpose: Fault tolerance and preventing stream blockage for event projections.
     *
     * How it works:
     * - If an @EventHandler in 'customer-group' (e.g., CustomerProjection) fails while
     *   processing an event (e.g., database constraint, foreign key issue, timeout),
     *   the processor normally gets stuck in an infinite retry loop.
     * - This bean registers a persistent database queue ('dead_letter_entry' table in PostgreSQL) "save to database".
     * - Instead of crashing the whole processor, failing events are safely quarantined in the DLQ (Dead Letter Queue)
     *   so you can inspect, diagnose, or replay them later without losing financial data.
     */

    @Bean
    public ConfigurerModule deadLetterQueueConfigurerModule() {
        return configurer -> configurer.eventProcessing().registerDeadLetterQueue(
                "customer-group",
                config -> JpaSequencedDeadLetterQueue.builder()
                        .processingGroup("customer-group")
                        .entityManagerProvider(config.getComponent(EntityManagerProvider.class))
                        .transactionManager(config.getComponent(TransactionManager.class))
                        .serializer(config.eventSerializer())
                        .build()
        );
    }

    /**
     * 3. DEAD LETTER RETRY & ENQUEUE POLICY
     * -------------------------------------------------------------------------------------
     * Purpose: Controls retry attempts before giving up or evicting (kick out or discard) a poisoned event.
     *
     * How it works:
     * - Defines the rules for what happens when an event fails inside 'customer-group'.
     * - Configured with a max retry limit of 5. When a failed event is retried, Axon increments
     *   the retry count in the diagnostics metadata.
     * - Once retries reach the limit (5 times), the policy stops retrying (evicts or quarantines it)
     *   to prevent exhausting system CPU and database resources on permanent errors.
     */

    @Bean
    public ConfigurerModule enqueuePolicyConfigurerModule() {
        return configurer -> configurer.eventProcessing().registerDeadLetterPolicy(
                "customer-group", config -> new RetryConstrainedEnqueuePolicy(5)
        );
    }
}
