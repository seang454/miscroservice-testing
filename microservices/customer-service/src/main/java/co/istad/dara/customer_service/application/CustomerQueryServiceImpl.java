package co.istad.dara.customer_service.application;

import co.istad.dara.common.dto.PageResponse;
import co.istad.dara.customer_service.application.dto.query.CustomerResponse;
import co.istad.dara.customer_service.application.projection.GetCustomerByIdQuery;
import co.istad.dara.customer_service.application.projection.GetCustomerQuery;
import lombok.RequiredArgsConstructor;
import org.axonframework.eventsourcing.eventstore.EventStore;
import org.axonframework.messaging.Message;
import org.axonframework.messaging.responsetypes.ResponseTypes;
import org.axonframework.queryhandling.QueryGateway;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CustomerQueryServiceImpl implements CustomerQueryService {

    // QueryGateway: Dispatches queries to your @QueryHandler methods to read CURRENT state from read tables (customers, etc.)
    private final QueryGateway queryGateway;
    // EventStore: Directly reads the append-only event stream (domain_event_entry) to get HISTORICAL change logs / audit trail
    private final EventStore eventStore;

    @Override
    public List<?> getCustomerHistory(UUID customerId) {
        return eventStore.readEvents(customerId.toString())
                .asStream()
                .map(Message::getPayload)
                .toList();
    }

    @Override
    public PageResponse getAllCustomers(int pageNumber, int pageSize) {

        GetCustomerQuery getCustomerQuery = new GetCustomerQuery();
        getCustomerQuery.setPageNumber(pageNumber);
        getCustomerQuery.setPageSize(pageSize);

        // queryGateway.query(...) returns CompletableFuture<PageResponse> (asynchronous).
        // .join() blocks synchronously until the @QueryHandler completes and returns the PageResponse.

        return queryGateway
                .query(getCustomerQuery, ResponseTypes.instanceOf(PageResponse.class))
                .join();
    }

    @Override
    public CustomerResponse getCustomerById(UUID customerId) {
        GetCustomerByIdQuery getCustomerByIdQuery = new GetCustomerByIdQuery(customerId);
        return queryGateway
                .query(getCustomerByIdQuery, ResponseTypes.instanceOf(CustomerResponse.class))
                .join();
    }
}
