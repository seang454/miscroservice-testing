package co.istad.dara.customer_service.rest;

import co.istad.dara.customer_service.application.config.DeadLetterProcessor;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.concurrent.CompletableFuture;

@RestController
@RequestMapping("/dlq")
@RequiredArgsConstructor
public class DlqController {

    private final DeadLetterProcessor deadLetterProcessor;;

    @PostMapping("/{processing-group}/group")
    public CompletableFuture<Boolean> processAny(@PathVariable("processing-group") String processingGroup){
        return deadLetterProcessor.processorAnyFor(processingGroup);
    }
}

/*
POST /dlq/customer-group/group

[ HTTP Client / Admin ]
         │
         │ 1. POST /dlq/customer-group/group
         ▼
[ DlqController ]
         │
         │ 2. calls deadLetterProcessor.processorAnyFor("customer-group")
         ▼
[ DeadLetterProcessor (THIS CLASS) ]
         │
         │ 3. Finds SequencedDeadLetterProcessor in memory
         │ 4. Offloads work to Background Thread Pool (5 threads)
         ▼
[ letterProcessor.processAny() ]
         │
         │ 5. Queries PostgreSQL 'dead_letter_entry' table
         ▼
┌────────────────────────────────────────────────────────┐
│  Did it find a failed event in 'dead_letter_entry'?    │
└───────────────────────────┬────────────────────────────┘
                            │
            ┌───────────────┴───────────────┐
            ▼ YES                           ▼ NO
 Re-runs CustomerProjection           Returns false
 (Tries saving to DB again)           (Queue is clean)
            │
    ┌───────┴───────┐
    ▼ SUCCESS       ▼ FAILS AGAIN
 Deletes row from   Increments retry count
 dead_letter_entry  (up to 5 max retries)
 Returns true       Returns false

 */