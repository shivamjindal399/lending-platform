package com.lending.customer.address;

import com.lending.customer.api.dto.AddressRequest;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class AddressService {

    private final CustomerAddressRepository repository;
    private final Clock clock;

    public AddressService(CustomerAddressRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** Makes this the active address of its type; the previous one is kept but deactivated. */
    public void replace(String customerId, AddressType type, String source, AddressRequest address) {
        repository.findByCustomerIdAndAddressTypeAndActiveTrue(customerId, type).forEach(CustomerAddress::deactivate);
        repository.save(new CustomerAddress(UUID.randomUUID().toString(), customerId, type, source,
                address.line1(), address.line2(), address.city(), address.state(), address.pincode(), clock.instant()));
    }

    public List<CustomerAddress> activeAddresses(String customerId) {
        return repository.findByCustomerIdAndActiveTrueOrderByAddressType(customerId);
    }
}
