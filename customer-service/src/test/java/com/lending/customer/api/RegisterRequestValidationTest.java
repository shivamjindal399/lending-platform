package com.lending.customer.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.lending.customer.api.dto.AddressRequest;
import com.lending.customer.api.dto.RegisterRequest;
import com.lending.customer.customer.Gender;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.time.LocalDate;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

class RegisterRequestValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void validRequestPasses() {
        assertThat(violations(request("ABCDE1234F", "rahul@mail.com", "560038"))).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({
            "ABCD1234F,  rahul@mail.com, 560038, pan",
            "ABCDE12345, rahul@mail.com, 560038, pan",
            "12345ABCDE, rahul@mail.com, 560038, pan",
            "ABCDE1234F, rahul@mail,     560038, email",
            "ABCDE1234F, rahul.mail.com, 560038, email",
            "ABCDE1234F, rahul@mail.com, 056003, currentAddress.pincode",
            "ABCDE1234F, rahul@mail.com, 56003,  currentAddress.pincode"})
    void invalidFieldsAreReported(String pan, String email, String pincode, String field) {
        assertThat(violations(request(pan, email, pincode))).containsExactly(field);
    }

    private Set<String> violations(RegisterRequest request) {
        return validator.validate(request).stream()
                .map(ConstraintViolation::getPropertyPath).map(Object::toString).collect(Collectors.toSet());
    }

    private static RegisterRequest request(String pan, String email, String pincode) {
        return new RegisterRequest("Rahul Sharma", LocalDate.of(1990, 5, 15), Gender.MALE, email, pan,
                new AddressRequest("12 MG Road", null, "Bengaluru", "Karnataka", pincode), null);
    }
}
