package co.istad.dara.customer_service.application.listener;

import co.istad.dara.customer_service.application.mapper.CustomerApplicationMapper;
import co.istad.dara.customer_service.data.entity.AddressEntity;
import co.istad.dara.customer_service.data.entity.CustomerEntity;
import co.istad.dara.customer_service.data.entity.CustomerSegmentEntity;
import co.istad.dara.customer_service.data.repository.CustomerRepository;
import co.istad.dara.customer_service.data.repository.CustomerSegmentRepository;
import co.istad.dara.customer_service.domain.event.CustomerCreatedEvent;
import co.istad.dara.customer_service.domain.event.CustomerPhoneNumberChangedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.axonframework.config.ProcessingGroup;
import org.axonframework.eventhandling.EventHandler;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
@RequiredArgsConstructor
@Slf4j
@ProcessingGroup("customer-group") // This name of @ProcessingGroup must be the same as we configure Axon
public class CustomerProjection {
    // In best practice In practice Projections are implemented
    // as both Event Handling Components and Query Handling Components

    private final CustomerRepository customerRepository;
    private final CustomerSegmentRepository customerSegmentRepository;
    private final CustomerApplicationMapper customerApplicationMapper;

    @EventHandler
    public void on(CustomerCreatedEvent customerCreatedEvent){
        log.info("on CustomerCreatedEvent: {}", customerCreatedEvent);

        CustomerEntity customerEntity =
                customerApplicationMapper.customerCreateEventToCustomerEntity(customerCreatedEvent);

        log.info("on customerEntity: {}", customerEntity);

        /*
         * Rule of Thumb in JPA: Whenever you have a bidirectional relationship (mappedBy on the parent, @JoinColumn on the child), you must always set the reference on the child so Hibernate knows what value to put into the foreign key column.
         * Bidirectional @OneToOne
            - Side A (The Parent / Inverse side):
                  Has mappedBy = "customer" → Says: "I don't hold the foreign key column in my table. Look at the field named customer inside AddressEntity."
            - Side B (The Child / Owning side):
                  Has @JoinColumn(name = "customer_id") → Says: "The addresses table physically owns the customer_id foreign key column."
         */
        // This tree lines is REQUIRED: Tells the child entities who their parent customer is
        customerEntity.getAddress().setCustomer(customerEntity);
        customerEntity.getContact().setCustomer(customerEntity);
        customerEntity.getKyc().setCustomer(customerEntity);



        // This is telling or set data of customerSegmentEntity (Customer's The Parent / Inverse side is customerSegmentEntity ) to customer
        CustomerSegmentEntity customerSegmentEntity = customerSegmentRepository
                .findById(customerCreatedEvent.customerSegmentId().customerSegmentId())
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND,"Segment not found"));
        customerEntity.setCustomerSegment(customerSegmentEntity);
        log.info("on customerEntity after all: {}", customerEntity);

        customerRepository.save(customerEntity);
    }

    @EventHandler
    public void on(CustomerPhoneNumberChangedEvent customerPhoneNumberChangedEvent){
        log.info("on CustomerPhoneNumberChangedEvent: {}", customerPhoneNumberChangedEvent);

        CustomerEntity customerEntity = customerRepository
                .findById(customerPhoneNumberChangedEvent.customerId().getValue())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Customer not found"));

        customerEntity.setPhoneNumber(customerPhoneNumberChangedEvent.phoneNumber());
        customerRepository.save(customerEntity);
    }
}
