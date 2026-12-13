package com.lending.kyc.api;

import com.lending.common.api.ApiResponse;
import com.lending.common.web.Headers;
import com.lending.kyc.api.dto.KycRequestResponse;
import com.lending.kyc.service.KycService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/kyc")
public class KycController {

    private final KycService kycService;

    public KycController(KycService kycService) {
        this.kycService = kycService;
    }

    /** 202 Accepted: work continues in the background; poll the status endpoints. */
    @PostMapping("/{type}/initiate")
    public ResponseEntity<ApiResponse<KycRequestResponse>> initiate(@PathVariable String type,
                                                                    @RequestHeader(Headers.CUSTOMER_ID) String customerId) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.ok(kycService.initiate(type, customerId)));
    }

    @GetMapping("/requests/{requestId}")
    public ApiResponse<KycRequestResponse> get(@PathVariable String requestId) {
        return ApiResponse.ok(kycService.get(requestId));
    }

    @GetMapping("/customers/{customerId}/latest")
    public ApiResponse<KycRequestResponse> latest(@PathVariable String customerId) {
        return ApiResponse.ok(kycService.latest(customerId));
    }

    @GetMapping("/customers/{customerId}/history")
    public ApiResponse<List<KycRequestResponse>> history(@PathVariable String customerId) {
        return ApiResponse.ok(kycService.history(customerId));
    }
}
