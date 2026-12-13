package com.lending.customer.status;

import com.lending.common.error.ApiException;
import com.lending.customer.address.AddressService;
import com.lending.customer.address.AddressType;
import com.lending.customer.api.dto.CustomerResponse;
import com.lending.customer.api.dto.StatusHistoryResponse;
import com.lending.customer.api.dto.StatusUpdateRequest;
import com.lending.customer.customer.Customer;
import com.lending.customer.customer.CustomerErrorCode;
import com.lending.customer.customer.CustomerRepository;
import com.lending.customer.customer.CustomerStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Applies status events coming from the KYC Service.
 * Idempotent (same eventId twice = applied once) because the KYC outbox delivers at least once.
 */
@Service
public class CustomerStatusService {

    private static final Logger log = LoggerFactory.getLogger(CustomerStatusService.class);

    private final CustomerRepository customerRepository;
    private final CustomerStatusHistoryRepository historyRepository;
    private final AddressService addressService;
    private final Clock clock;

    public CustomerStatusService(CustomerRepository customerRepository,
                                 CustomerStatusHistoryRepository historyRepository,
                                 AddressService addressService, Clock clock) {
        this.customerRepository = customerRepository;
        this.historyRepository = historyRepository;
        this.addressService = addressService;
        this.clock = clock;
    }

    @Transactional
    public CustomerResponse changeStatus(String customerId, StatusUpdateRequest request, String changedBy) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new ApiException(CustomerErrorCode.CUSTOMER_NOT_FOUND));

        if (historyRepository.existsByEventId(request.eventId())) {
            log.info("Status event {} already applied, ignoring duplicate", request.eventId());
            return CustomerResponse.from(customer, addressService.activeAddresses(customerId));
        }
        CustomerStatus from = customer.getStatus();
        if (!from.canMoveTo(request.status())) {
            throw new ApiException(CustomerErrorCode.INVALID_STATUS_TRANSITION,
                    "Cannot move customer from " + from + " to " + request.status());
        }

        Instant now = clock.instant();
        customer.moveTo(request.status(), now);
        historyRepository.save(new CustomerStatusHistory(customerId, from, request.status(), changedBy,
                request.reason(), request.eventId(), now));
        if (request.status() == CustomerStatus.KYC_VERIFIED && request.kycAddress() != null) {
            addressService.replace(customerId, AddressType.KYC, request.kycAddress().source(),
                    request.kycAddress().address());
        }
        customerRepository.flush();
        log.info("Customer {} moved {} -> {} by {}", customerId, from, request.status(), changedBy);
        return CustomerResponse.from(customer, addressService.activeAddresses(customerId));
    }

    @Transactional(readOnly = true)
    public List<StatusHistoryResponse> history(String customerId) {
        return historyRepository.findByCustomerIdOrderByIdAsc(customerId).stream()
                .map(StatusHistoryResponse::from).toList();
    }
}
