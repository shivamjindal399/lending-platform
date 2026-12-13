package com.lending.customer.api;

import com.lending.common.api.ApiResponse;
import com.lending.common.security.ServiceTokenFilter;
import com.lending.common.web.Headers;
import com.lending.customer.api.dto.CustomerResponse;
import com.lending.customer.api.dto.KycProfileResponse;
import com.lending.customer.api.dto.RegisterRequest;
import com.lending.customer.api.dto.StatusHistoryResponse;
import com.lending.customer.api.dto.StatusUpdateRequest;
import com.lending.customer.api.dto.UpdateRequest;
import com.lending.customer.customer.CustomerService;
import com.lending.customer.status.CustomerStatusService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Internal API. Which caller may use which endpoint is set in application.yml (internal-auth.callers):
 * the BFF gets profile endpoints, kyc-service gets kyc-profile and status only.
 */
@RestController
@RequestMapping("/internal/customers")
public class CustomerController {

    private final CustomerService customerService;
    private final CustomerStatusService statusService;

    public CustomerController(CustomerService customerService, CustomerStatusService statusService) {
        this.customerService = customerService;
        this.statusService = statusService;
    }

    /** user id and mobile come from the BFF, which took them from the verified access token. */
    @PostMapping
    public ResponseEntity<ApiResponse<CustomerResponse>> register(
            @RequestHeader(Headers.USER_ID) String userId,
            @RequestHeader(Headers.USER_MOBILE) String mobile,
            @RequestHeader(value = Headers.IDEMPOTENCY_KEY, required = false) String idempotencyKey,
            @Valid @RequestBody RegisterRequest request) {
        CustomerService.RegisterResult result = customerService.register(userId, mobile, idempotencyKey, request);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(ApiResponse.ok(result.customer()));
    }

    @GetMapping("/{customerId}")
    public ApiResponse<CustomerResponse> get(@PathVariable String customerId) {
        return ApiResponse.ok(customerService.get(customerId));
    }

    @GetMapping("/by-user/{userId}")
    public ApiResponse<CustomerResponse> getByUser(@PathVariable String userId) {
        return ApiResponse.ok(customerService.getByUserId(userId));
    }

    @PatchMapping("/{customerId}")
    public ApiResponse<CustomerResponse> update(@PathVariable String customerId,
                                                @Valid @RequestBody UpdateRequest request) {
        return ApiResponse.ok(customerService.update(customerId, request));
    }

    @PutMapping("/{customerId}/status")
    public ApiResponse<CustomerResponse> changeStatus(@PathVariable String customerId,
                                                      @Valid @RequestBody StatusUpdateRequest request,
                                                      HttpServletRequest httpRequest) {
        String caller = (String) httpRequest.getAttribute(ServiceTokenFilter.CALLER_ATTRIBUTE);
        return ApiResponse.ok(statusService.changeStatus(customerId, request, caller));
    }

    @GetMapping("/{customerId}/status-history")
    public ApiResponse<List<StatusHistoryResponse>> statusHistory(@PathVariable String customerId) {
        return ApiResponse.ok(statusService.history(customerId));
    }

    /** Unmasked PAN / DOB for the KYC registry lookup. Allowed for kyc-service only. */
    @GetMapping("/{customerId}/kyc-profile")
    public ApiResponse<KycProfileResponse> kycProfile(@PathVariable String customerId) {
        return ApiResponse.ok(customerService.kycProfile(customerId));
    }
}
