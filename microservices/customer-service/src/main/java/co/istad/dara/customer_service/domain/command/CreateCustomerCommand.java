package co.istad.dara.customer_service.domain.command;

import co.istad.dara.common.domain.valueobject.CustomerId;
import co.istad.dara.common.domain.valueobject.CustomerSegmentId;
import co.istad.dara.customer_service.domain.valueobject.*;
import org.axonframework.modelling.command.TargetAggregateIdentifier;

import java.time.LocalDate;

// the command is similar to dto
public record CreateCustomerCommand(
        /*
        If you remove @TargetAggregateIdentifier from ChangePhoneNumberCommand: Axon will throw an exception immediately when you dispatch "like commandGateway.sendAndWait " the command:
        " Command does not have an identifier property " . No @TargetAggregateIdentifier found.
        So. Axon won't know which customer to update or create and will reject the command.
         */
        @TargetAggregateIdentifier
        CustomerId customerId,
        CustomerName name,
        CustomerEmail email,
        CustomerGender gender,
        String phoneNumber,
        LocalDate dob,
        Kyc kyc,
        Address address,
        Contact contact,
        CustomerSegmentId customerSegmentId
) {
}
