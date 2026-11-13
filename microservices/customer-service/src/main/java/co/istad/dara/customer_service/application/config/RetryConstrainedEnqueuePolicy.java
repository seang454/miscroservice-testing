package co.istad.dara.customer_service.application.config;

import org.axonframework.eventhandling.EventMessage;
import org.axonframework.messaging.MetaData;
import org.axonframework.messaging.deadletter.DeadLetter;
import org.axonframework.messaging.deadletter.Decisions;
import org.axonframework.messaging.deadletter.EnqueueDecision;
import org.axonframework.messaging.deadletter.EnqueuePolicy;

public class RetryConstrainedEnqueuePolicy implements EnqueuePolicy<EventMessage<?>> {

    private static final String RETRY_COUNT_KEY = "retries";

    private final int retryConstraint;

    public RetryConstrainedEnqueuePolicy(int retryConstraint) {
        this.retryConstraint = retryConstraint;
    }

    @Override
    public EnqueueDecision<EventMessage<?>> decide(DeadLetter<? extends EventMessage<?>> letter, Throwable cause) {
        final int retries = (int) letter.diagnostics().getOrDefault("retries", -1);
        System.out.println("Retries: " + retries);
        if (retries < retryConstraint) {
            return Decisions.requeue(cause, l -> l.diagnostics().and("retries", retries + 1));
        }
        return Decisions.evict();
    }

//    @Override
//    public EnqueueDecision<EventMessage<?>> decide(DeadLetter<? extends EventMessage<?>> letter, Throwable cause) {
//        // Read the current number of retry attempts from the letter's diagnostics metadata (defaults to 0 if not set)
//        int retries = (int) letter.diagnostics().getOrDefault("retries", 0);
//        System.out.println("Retries: " + retries);
//        // 1. FIRST-TIME FAILURE: Event just failed in the stream
//        if (retries == 0) {
//            System.out.println("ENQUEUE");
//        // Decisions.enqueue:
//        // Takes the failed event from the live stream and writes it as a NEW entry
//        // into the 'dead_letter_entry' database table with an initial retry count of 0.
//            return Decisions.enqueue(cause, l -> MetaData.with(RETRY_COUNT_KEY, 0));
//        // 2. RETRY LIMIT EXCEEDED: Failed too many times (e.g. >= 5)
//        } else if (retries >= retryConstraint) {
//            System.out.println("CONDITION");
//        // Decisions.evict:
//        // Discards/deletes the dead letter permanently from the queue.
//        // This prevents an unrecoverable poison pill from looping forever and consuming resources.
//            return Decisions.evict();
//        // 3. SUBSEQUENT FAILURE: Already in DLQ, retried, but failed again
//        } else {
//            System.out.println("REQUEUE");
//        // Decisions.requeue:
//        // Keeps the existing letter inside the 'dead_letter_entry' table, updates the error cause,
//        // and increments the retry count (retries + 1) for the next processing attempt.
//            return Decisions.requeue(cause, l -> l.diagnostics().and(RETRY_COUNT_KEY, retries + 1));
//        }
//    }
}
