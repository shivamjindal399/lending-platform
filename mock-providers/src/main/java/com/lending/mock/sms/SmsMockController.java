package com.lending.mock.sms;

import com.lending.common.api.ApiResponse;
import com.lending.common.error.ApiException;
import com.lending.common.error.CommonErrorCode;
import com.lending.common.pii.PiiMasker;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Mock SMS gateway. Keeps the last message per mobile in memory, so tests (Postman) can read the
 * OTP from GET /mock/sms/latest instead of a phone. The OTP is never written to logs.
 */
@RestController
@RequestMapping("/mock/sms")
public class SmsMockController {

    /** Sending to this number fails, to demonstrate SMS_SEND_FAILED handling. */
    static final String FAILING_MOBILE = "9999999999";

    private static final Logger log = LoggerFactory.getLogger(SmsMockController.class);
    private static final Pattern OTP_IN_MESSAGE = Pattern.compile("\\b(\\d{6})\\b");

    private final Map<String, SentSms> lastSmsByMobile = new ConcurrentHashMap<>();

    public record SendRequest(String mobile, String message) {
    }

    public record SentSms(String mobile, String message, String otp, Instant sentAt) {
    }

    @PostMapping("/send")
    public ResponseEntity<ApiResponse<Map<String, String>>> send(@RequestBody SendRequest request) {
        if (FAILING_MOBILE.equals(request.mobile())) {
            log.info("Simulating SMS gateway failure for {}", PiiMasker.maskMobile(request.mobile()));
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(ApiResponse.fail("SMS_GATEWAY_DOWN", "Simulated gateway failure"));
        }
        Matcher matcher = OTP_IN_MESSAGE.matcher(request.message() == null ? "" : request.message());
        String otp = matcher.find() ? matcher.group(1) : null;
        lastSmsByMobile.put(request.mobile(), new SentSms(request.mobile(), request.message(), otp, Instant.now()));
        log.info("SMS accepted for {}", PiiMasker.maskMobile(request.mobile()));
        return ResponseEntity.ok(ApiResponse.ok(Map.of("status", "ACCEPTED")));
    }

    /** DEV ONLY: lets automated tests read the OTP that was "delivered". */
    @GetMapping("/latest")
    public ApiResponse<SentSms> latest(@RequestParam String mobile) {
        SentSms sms = lastSmsByMobile.get(mobile);
        if (sms == null) {
            throw new ApiException(CommonErrorCode.NOT_FOUND, "No SMS sent to this mobile yet");
        }
        return ApiResponse.ok(sms);
    }
}
