package com.lending.customer.customer;

import com.lending.common.crypto.HmacHasher;
import com.lending.common.error.ApiException;
import com.lending.common.error.CommonErrorCode;
import com.lending.customer.address.AddressService;
import com.lending.customer.address.AddressType;
import com.lending.customer.api.dto.CustomerResponse;
import com.lending.customer.api.dto.KycProfileResponse;
import com.lending.customer.api.dto.RegisterRequest;
import com.lending.customer.api.dto.UpdateRequest;
import com.lending.customer.idempotency.IdempotencyKey;
import com.lending.customer.idempotency.IdempotencyKeyRepository;
import com.lending.customer.status.CustomerStatusHistory;
import com.lending.customer.status.CustomerStatusHistoryRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Registration and profile management. Status changes from KYC live in CustomerStatusService. */
@Service
public class CustomerService {

    public static final String USER_SOURCE = "USER";

    private final CustomerRepository customerRepository;
    private final AddressService addressService;
    private final CustomerStatusHistoryRepository historyRepository;
    private final IdempotencyKeyRepository idempotencyRepository;
    private final AgeEligibility ageEligibility;
    private final HmacHasher hasher;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public CustomerService(CustomerRepository customerRepository, AddressService addressService,
                           CustomerStatusHistoryRepository historyRepository,
                           IdempotencyKeyRepository idempotencyRepository, AgeEligibility ageEligibility,
                           HmacHasher hasher, JsonMapper jsonMapper, Clock clock) {
        this.customerRepository = customerRepository;
        this.addressService = addressService;
        this.historyRepository = historyRepository;
        this.idempotencyRepository = idempotencyRepository;
        this.ageEligibility = ageEligibility;
        this.hasher = hasher;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    public record RegisterResult(CustomerResponse customer, boolean created) {
    }

    /**
     * Creates the customer for an Auth user.
     * - Same Idempotency-Key + same body again: returns the original result (no duplicate).
     * - Same key, different body: 422.
     * - No key (or a new key) but the user already has a customer: 409. UNIQUE(user_id) is the
     *   last line of defence if two requests race.
     */
    @Transactional
    public RegisterResult register(String userId, String mobile, String idempotencyKey, RegisterRequest request) {
        String requestHash = hasher.hash(jsonMapper.writeValueAsString(request));
        if (idempotencyKey != null) {
            Optional<IdempotencyKey> previous =
                    idempotencyRepository.findById(new IdempotencyKey.Id(userId, idempotencyKey));
            if (previous.isPresent()) {
                if (!previous.get().getRequestHash().equals(requestHash)) {
                    throw new ApiException(CustomerErrorCode.IDEMPOTENCY_KEY_REUSED);
                }
                return new RegisterResult(toResponse(load(previous.get().getCustomerId())), false);
            }
        }
        if (customerRepository.findByUserId(userId).isPresent()) {
            throw new ApiException(CustomerErrorCode.CUSTOMER_ALREADY_REGISTERED);
        }
        ageEligibility.check(request.dob());
        String pan = request.pan().toUpperCase(Locale.ROOT);
        String panHash = hasher.hash(pan);
        if (customerRepository.existsByPanHash(panHash)) {
            throw new ApiException(CustomerErrorCode.PAN_ALREADY_REGISTERED);
        }

        Instant now = clock.instant();
        Customer customer = customerRepository.save(new Customer(UUID.randomUUID().toString(), userId, mobile,
                request.fullName().trim(), request.dob(), request.gender(), request.email().trim().toLowerCase(Locale.ROOT),
                pan, panHash, now));
        addressService.replace(customer.getId(), AddressType.CURRENT, USER_SOURCE, request.currentAddress());
        if (request.permanentAddress() != null) {
            addressService.replace(customer.getId(), AddressType.PERMANENT, USER_SOURCE, request.permanentAddress());
        }
        historyRepository.save(new CustomerStatusHistory(customer.getId(), null, CustomerStatus.REGISTERED,
                "customer", "Registration", null, now));
        if (idempotencyKey != null) {
            idempotencyRepository.save(new IdempotencyKey(new IdempotencyKey.Id(userId, idempotencyKey),
                    requestHash, customer.getId(), now));
        }
        return new RegisterResult(toResponse(customer), true);
    }

    @Transactional(readOnly = true)
    public CustomerResponse get(String customerId) {
        return toResponse(load(customerId));
    }

    @Transactional(readOnly = true)
    public CustomerResponse getByUserId(String userId) {
        return customerRepository.findByUserId(userId).map(this::toResponse)
                .orElseThrow(() -> new ApiException(CustomerErrorCode.CUSTOMER_NOT_FOUND));
    }

    @Transactional(readOnly = true)
    public KycProfileResponse kycProfile(String customerId) {
        return KycProfileResponse.from(load(customerId));
    }

    /** Partial update of editable fields. KYC-sourced fields are frozen once KYC has started. */
    @Transactional
    public CustomerResponse update(String customerId, UpdateRequest request) {
        Customer customer = load(customerId);
        if (request.version() != null && request.version() != customer.getVersion()) {
            throw new ApiException(CommonErrorCode.VERSION_CONFLICT);
        }
        if (request.touchesKycFields() && customer.getStatus().kycFieldsLocked()) {
            throw new ApiException(CustomerErrorCode.KYC_FIELDS_LOCKED);
        }
        Instant now = clock.instant();
        if (request.fullName() != null) {
            customer.changeFullName(request.fullName().trim(), now);
        }
        if (request.dob() != null) {
            ageEligibility.check(request.dob());
            customer.changeDob(request.dob(), now);
        }
        if (request.pan() != null) {
            String pan = request.pan().toUpperCase(Locale.ROOT);
            String panHash = hasher.hash(pan);
            if (customerRepository.existsByPanHashAndIdNot(panHash, customerId)) {
                throw new ApiException(CustomerErrorCode.PAN_ALREADY_REGISTERED);
            }
            customer.changePan(pan, panHash, now);
        }
        if (request.gender() != null) {
            customer.changeGender(request.gender(), now);
        }
        if (request.email() != null) {
            customer.changeEmail(request.email().trim().toLowerCase(Locale.ROOT), now);
        }
        if (request.currentAddress() != null) {
            addressService.replace(customerId, AddressType.CURRENT, USER_SOURCE, request.currentAddress());
            customer.addressChanged(now);
        }
        if (request.permanentAddress() != null) {
            addressService.replace(customerId, AddressType.PERMANENT, USER_SOURCE, request.permanentAddress());
            customer.addressChanged(now);
        }
        customerRepository.flush(); // apply the optimistic-lock check now, inside this method
        return toResponse(customer);
    }

    Customer load(String customerId) {
        return customerRepository.findById(customerId)
                .orElseThrow(() -> new ApiException(CustomerErrorCode.CUSTOMER_NOT_FOUND));
    }

    CustomerResponse toResponse(Customer customer) {
        return CustomerResponse.from(customer, addressService.activeAddresses(customer.getId()));
    }
}
