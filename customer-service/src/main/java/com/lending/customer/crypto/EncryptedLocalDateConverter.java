package com.lending.customer.crypto;

import com.lending.common.crypto.AesGcmEncryptor;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.time.LocalDate;
import org.springframework.stereotype.Component;

/** Same as {@link EncryptedStringConverter}, for date of birth. */
@Component
@Converter
public class EncryptedLocalDateConverter implements AttributeConverter<LocalDate, String> {

    private final AesGcmEncryptor encryptor;

    public EncryptedLocalDateConverter(AesGcmEncryptor encryptor) {
        this.encryptor = encryptor;
    }

    @Override
    public String convertToDatabaseColumn(LocalDate date) {
        return date == null ? null : encryptor.encrypt(date.toString());
    }

    @Override
    public LocalDate convertToEntityAttribute(String cipherText) {
        return cipherText == null ? null : LocalDate.parse(encryptor.decrypt(cipherText));
    }
}
