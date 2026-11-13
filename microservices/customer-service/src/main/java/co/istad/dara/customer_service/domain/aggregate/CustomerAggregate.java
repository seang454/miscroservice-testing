package co.istad.dara.customer_service.domain.aggregate;

import co.istad.dara.common.domain.valueobject.CustomerId;
import co.istad.dara.common.domain.valueobject.CustomerSegmentId;
import co.istad.dara.customer_service.data.repository.CustomerRepository;
import co.istad.dara.customer_service.domain.command.ChangePhoneNumberCommand;
import co.istad.dara.customer_service.domain.command.CreateCustomerCommand;
import co.istad.dara.customer_service.domain.event.CustomerCreatedEvent;
import co.istad.dara.customer_service.domain.event.CustomerPhoneNumberChangedEvent;
import co.istad.dara.customer_service.domain.valueobject.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.axonframework.commandhandling.CommandHandler;
import org.axonframework.eventsourcing.EventSourcingHandler;
import org.axonframework.modelling.command.AggregateIdentifier;
import org.axonframework.modelling.command.AggregateLifecycle;
import org.axonframework.spring.stereotype.Aggregate;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;

@Aggregate
@NoArgsConstructor
@Getter
@EqualsAndHashCode
@Slf4j
public class CustomerAggregate {

    // This is mark as the primary key of aggregate
    @AggregateIdentifier
    private CustomerId customerId;

    private CustomerName name;
    private CustomerEmail email;
    private String phoneNumber;
    private CustomerGender gender;
    private LocalDate dob;
    private Kyc kyc;
    private Address address;
    private Contact contact;
    private CustomerSegmentId customerSegmentId;
    private List<String> failureMessages;


    // Domain logic for creating customer
    // Constructor @CommandHandler is required for the first event if we do not implement it will error
    // cuz when this aggregate work it will select the first event from constructor
    // (first event)
    @CommandHandler
    public CustomerAggregate(CreateCustomerCommand createCustomerCommand,
                             CustomerRepository customerRepository){

        // Perform domain logic
        // Validation email, phoneNumber ...

        // validatePhoneNumber(createCustomerCommand.phoneNumber());

        if (customerRepository.existsByPhoneNumber(createCustomerCommand.phoneNumber())){
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Phone number already exist");
        }

        // so after we validated and logic on domain already or have done with aggregate event successfully we have to publish event
        // publish event -> CustomerCreatedEvent
        // when we publish event everything (attribute) we configured in command should same as (all attribute ) of CustomerCreatedEvent

        CustomerCreatedEvent customerCreatedEvent = CustomerCreatedEvent.builder()
                .customerId(createCustomerCommand.customerId())
                .name(createCustomerCommand.name())
                .email(createCustomerCommand.email())
                .gender(createCustomerCommand.gender())
                .phoneNumber(createCustomerCommand.phoneNumber())
                .dob(createCustomerCommand.dob())
                .kyc(createCustomerCommand.kyc())
                .address(createCustomerCommand.address())
                .contact(createCustomerCommand.contact())
                .customerSegmentId(createCustomerCommand.customerSegmentId())
                .build();

        // allow AggregateLifecycle will study about our event sourcing like
        // -- load data from database
        // -- consider it is new or old event and consider it add new or append or update
        // Reads the event and saves JPA entities into the database (customerRepository.save(...)).
        AggregateLifecycle.apply(customerCreatedEvent);
    }


    //(Not the first event cuz it is use method)
    //(second event)
    @CommandHandler
    public CustomerId handler(ChangePhoneNumberCommand changePhoneNumberCommand,
                              CustomerRepository customerRepository){

        log.info("Change phone number in aggregate: {}", changePhoneNumberCommand);
        if (!customerRepository.existsById(changePhoneNumberCommand.customerId().getValue())){
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Customer's uuid not found");
        }
        if (customerRepository.existsByPhoneNumber(changePhoneNumberCommand.phoneNumber())){
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Phone number already exist");
        }

        log.info("Handle ChangePhoneNumberCommand: {}", changePhoneNumberCommand);
        CustomerPhoneNumberChangedEvent customerPhoneNumberChangedEvent = CustomerPhoneNumberChangedEvent.builder()
                .customerId(changePhoneNumberCommand.customerId())
                .phoneNumber(changePhoneNumberCommand.phoneNumber())
                .build();

        AggregateLifecycle.apply(customerPhoneNumberChangedEvent);

        return this.customerId;
    }


    // Mutates the in-memory state of this Aggregate (called when a new event is applied,
   // or when Axon replays historical events from the Event Store to reconstruct the Aggregate).
    @EventSourcingHandler
    public void on(CustomerCreatedEvent customerCreatedEvent){
        this.customerId = customerCreatedEvent.customerId(); // important
        this.name = customerCreatedEvent.name();
        this.email = customerCreatedEvent.email();
        this.gender = customerCreatedEvent.gender();
        this.phoneNumber = customerCreatedEvent.phoneNumber();
        this.dob = customerCreatedEvent.dob();
        this.kyc = customerCreatedEvent.kyc();
        this.address = customerCreatedEvent.address();
        this.contact = customerCreatedEvent.contact();
        this.customerSegmentId = customerCreatedEvent.customerSegmentId();
    }

    @EventSourcingHandler
    public void on(CustomerPhoneNumberChangedEvent customerPhoneNumberChangedEvent){
        this.customerId = customerPhoneNumberChangedEvent.customerId();
        this.phoneNumber = customerPhoneNumberChangedEvent.phoneNumber();
    }

}

/*
3. Why is @EventSourcingHandler so important? (Replaying Events)
    In Event Sourcing, when an existing customer wants to change their phone number tomorrow, Axon does not load the customer from a customers SQL table.
    Instead, Axon does this:

    (Axon Engine (Repository))
    Axon fetches all past events for that customer from domain_event_entry:
    Event 1: CustomerCreatedEvent
    Event 2: CustomerPhoneNumberChangedEvent
    Axon creates an empty new CustomerAggregate().

    (@EventSourcingHandler (Restoring State))
    Axon replays each event by passing it to your @EventSourcingHandler methods:
    Replays Event 1
            → @EventSourcingHandler on(CustomerCreatedEvent) sets this.name, this.phoneNumber.
    Replays Event 2
            → @EventSourcingHandler on(CustomerPhoneNumberChangedEvent) updates this.phoneNumber.
    Now the Aggregate is completely restored in memory with its latest state , ready to run your next @CommandHandler!

*** This the reason we restore it back

    To Know the Current State in Memory
    Because Event Sourcing doesn't store a single row with the customer's current data, the Aggregate must replay its past events to calculate its current state (current balance, current phone number).

    To Make Correct Business Decisions (Validate Rules)
    Before executing a new command (e.g., "Withdraw $100" or "Change Phone Number"), the Aggregate needs that restored state to check rules like:

    “Do they have enough balance?”
    “Is this phone number the same as their current one?”
    “Is the account active or frozen?”

    Complete History & Audit Trail (Zero Data Loss)
    Restoring from events guarantees you never lose the history of how and when the customer reached their current state.
*/


/*
 * =======================================================================================================
 *                     AXON COMMAND EXECUTION & AGGREGATE REHYDRATION LIFECYCLE
 * =======================================================================================================
 *
 *  User / Controller       Axon Engine (Repository)       @EventSourcingHandler         @CommandHandler
 *         |                           |                     (Restoring State)           (Business Logic)
 *         |                           |                             |                          |
 *    (1)  |-- ChangePhoneCommand ---->|                             |                          |
 *         |                           |                             |                          |
 *         |                    (2) Reads past events                |                          |
 *         |                        from domain_event_entry          |                          |
 *         |                           |                             |                          |
 *         |                    (3) Creates empty:                   |                          |
 *         |                        new CustomerAggregate()          |                          |
 *         |                           |                             |                          |
 *    (2)  |                           |--- Replay Event 1 --------->|                          |
 *         |                           |    (CustomerCreatedEvent)   | [Sets name, phone in RAM]|
 *         |                           |                             |                          |
 *    (3)  |                           |--- Replay Event 2 --------->|                          |
 *         |                           |    (PhoneChangedEvent)      | [Updates phone in RAM]   |
 *         |                           |                             |                          |
 *         |                           |                             +--------------------------+
 *         |                           |                             | AGGREGATE FULLY RESTORED |
 *         |                           |                             +--------------------------+
 *         |                           |                                                        |
 *    (4)  |                           |----------------- Execute Command --------------------->|
 *         |                           |                  handler(ChangePhoneNumberCommand)     |
 *         |                           |                                                        | [Checks business rules
 *         |                           |                                                        |  against restored state!]
 * =======================================================================================================
 */
