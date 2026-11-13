package co.istad.dara.customer_service.data.repository;

import co.istad.dara.customer_service.data.entity.CustomerEntity;
import co.istad.dara.customer_service.domain.valueobject.CustomerId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface CustomerRepository extends JpaRepository<CustomerEntity, UUID> {

    boolean existsByPhoneNumber(String phoneNumber);
    boolean existsByCustomerId(CustomerId customerId);
}
