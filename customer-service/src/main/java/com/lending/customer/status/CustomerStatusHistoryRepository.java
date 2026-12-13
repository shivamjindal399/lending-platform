package com.lending.customer.status;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerStatusHistoryRepository extends JpaRepository<CustomerStatusHistory, Long> {

    boolean existsByEventId(String eventId);

    List<CustomerStatusHistory> findByCustomerIdOrderByIdAsc(String customerId);
}
