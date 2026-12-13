package com.lending.customer.crypto;

import com.lending.common.crypto.AesGcmEncryptor;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import org.springframework.stereotype.Component;

/**
 * Field-level encryption done by JPA: the entity holds the plain value in memory,
 * the column holds AES-GCM ciphertext. Used for PAN.
 */
@Component
@Converter
public class EncryptedStringConverter implements AttributeConverter<String, String> {

    private final AesGcmEncryptor encryptor;

    public EncryptedStringConverter(AesGcmEncryptor encryptor) {
        this.encryptor = encryptor;
    }

    @Override
    public String convertToDatabaseColumn(String plain) {
        return encryptor.encrypt(plain);
    }

    @Override
    public String convertToEntityAttribute(String cipherText) {
        return encryptor.decrypt(cipherText);
    }
}
