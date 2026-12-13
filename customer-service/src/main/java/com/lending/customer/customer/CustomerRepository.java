package com.lending.customer.customer;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerRepository extends JpaRepository<Customer, String> {

    Optional<Customer> findByUserId(String userId);

    boolean existsByPanHash(String panHash);

    boolean existsByPanHashAndIdNot(String panHash, String id);
}
