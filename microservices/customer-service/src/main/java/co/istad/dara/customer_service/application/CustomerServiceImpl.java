package co.istad.dara.customer_service.application;

import co.istad.dara.common.domain.valueobject.CustomerId;
import co.istad.dara.customer_service.application.dto.create.CreateCustomerRequest;
import co.istad.dara.customer_service.application.dto.create.CreateCustomerResponse;
import co.istad.dara.customer_service.application.dto.update.ChangePhoneNumberRequest;
import co.istad.dara.customer_service.application.dto.update.ChangePhoneNumberResponse;
import co.istad.dara.customer_service.application.mapper.CustomerApplicationMapper;
import co.istad.dara.customer_service.domain.command.ChangePhoneNumberCommand;
import co.istad.dara.customer_service.domain.command.CreateCustomerCommand;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.axonframework.commandhandling.gateway.CommandGateway;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class CustomerServiceImpl implements CustomerService{
    private final CustomerApplicationMapper customerMapper;
    private final CommandGateway commandGateway;
//    In the Axon Framework (CQRS & Event Sourcing), CommandGateway is the convenient, high-level entry point used to send (dispatch) Commands to your Aggregates.
//    Whenever a user or REST controller wants to perform an action that changes state (e.g., Create Account, Deposit Money, Cancel Order), you use CommandGateway.
//    every method annotated with @CommandHandler gets the dispatch when you send that specific command via CommandGateway.

    @Override
    public ChangePhoneNumberResponse changePhoneNumber(UUID customerId, ChangePhoneNumberRequest changePhoneNumberRequest) {

        // Transfer data from request body to let command execute
        ChangePhoneNumberCommand changePhoneNumberCommand = ChangePhoneNumberCommand.builder()
                .customerId(new CustomerId(customerId))
                .phoneNumber(changePhoneNumberRequest.phoneNumber())
                .build();
        log.info("ChangePhoneNumberCommand: {}", changePhoneNumberCommand);

        /* Axon Official Rule: When you dispatch a command that creates an aggregate via a constructor @CommandHandler,
           Axon always extracts and returns the field annotated with @AggregateIdentifier.
            ```
            @AggregateIdentifier
            private CustomerId customerId; // 👈 This field's type is CustomerId!
            ```
          Because @AggregateIdentifier is of type CustomerId, Axon takes its value after the aggregate is created and returns it to commandGateway.sendAndWait(...).

         */

        CustomerId result = commandGateway.sendAndWait(changePhoneNumberCommand);
//        commandGateway.sendAndWait(changePhoneNumberCommand); // ← don't capture result, it's void

        return ChangePhoneNumberResponse.builder()
                .customerId(result.getValue())
                .phoneNumber(changePhoneNumberCommand.phoneNumber())
                .message("Phone number changed successfully")
                .build();
    }

    @Override
    public CreateCustomerResponse createCustomer(CreateCustomerRequest createCustomerRequest) {

        // Transfer data from request body to command execute
        CreateCustomerCommand createCustomerCommand = customerMapper
                .createCustomerRequestToCreateCustomerCommand(new CustomerId(UUID.randomUUID()), createCustomerRequest);
        log.info("CreateCustomerCommand: {}", createCustomerCommand);

        // Invoke and handle Axon command gateway
        CustomerId result = commandGateway.sendAndWait(createCustomerCommand);
        log.info("CommandGateway Result: {}", result);

        return CreateCustomerResponse.builder()
                .customerId(createCustomerCommand.customerId().getValue())
                .message("Customer saved successfully")
                .build();
    }
}
