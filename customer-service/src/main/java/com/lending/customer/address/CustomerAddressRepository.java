package com.lending.customer.address;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerAddressRepository extends JpaRepository<CustomerAddress, String> {

    List<CustomerAddress> findByCustomerIdAndActiveTrueOrderByAddressType(String customerId);

    List<CustomerAddress> findByCustomerIdAndAddressTypeAndActiveTrue(String customerId, AddressType type);
}
