package com.orbitdev.shared.apikey.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class EncryptionServiceTest {

    private EncryptionService encryptionService;

    @BeforeEach
    void setUp() {
        // 32 bytes = 256 bits, base64 encoded
        byte[] key = new byte[32];
        new java.security.SecureRandom().nextBytes(key);
        String encodedKey = Base64.getEncoder().encodeToString(key);
        encryptionService = new EncryptionService(encodedKey);
    }

    @Test
    void encryptDecryptRoundTrip() {
        String original = "sk-ant-api03-test-key-1234567890";
        byte[] encrypted = encryptionService.encrypt(original);
        String decrypted = encryptionService.decrypt(encrypted);
        assertEquals(original, decrypted);
    }

    @Test
    void encryptProducesDifferentCiphertextEachTime() {
        String original = "sk-ant-api03-same-key";
        byte[] encrypted1 = encryptionService.encrypt(original);
        byte[] encrypted2 = encryptionService.encrypt(original);
        assertNotEquals(Base64.getEncoder().encodeToString(encrypted1),
                Base64.getEncoder().encodeToString(encrypted2),
                "Each encryption should produce different ciphertext due to random IV");
    }

    @Test
    void decryptedValueMatchesOriginalForVariousInputs() {
        String[] inputs = {
                "sk-ant-api03-short",
                "a",
                "sk-ant-api03-a-very-long-api-key-that-has-many-characters-1234567890abcdef",
                "special chars: !@#$%^&*()_+-={}[]|\\:\";<>?,./"
        };
        for (String input : inputs) {
            byte[] encrypted = encryptionService.encrypt(input);
            assertEquals(input, encryptionService.decrypt(encrypted));
        }
    }

    @Test
    void encryptedOutputContainsIvPlusCiphertext() {
        String original = "test";
        byte[] encrypted = encryptionService.encrypt(original);
        // IV is 12 bytes, ciphertext + GCM tag must be at least 16 bytes (tag) + plaintext length
        assertTrue(encrypted.length > 12 + 16, "Encrypted output should be IV (12) + ciphertext + tag (16+)");
    }

    @Test
    void constructorThrowsOnMissingKey() {
        assertThrows(IllegalStateException.class, () -> new EncryptionService(""));
        assertThrows(IllegalStateException.class, () -> new EncryptionService("  "));
    }

    @Test
    void constructorThrowsOnWrongKeyLength() {
        String shortKey = Base64.getEncoder().encodeToString(new byte[16]); // 16 bytes, not 32
        assertThrows(IllegalStateException.class, () -> new EncryptionService(shortKey));
    }

    @Test
    void decryptWithTamperedDataThrows() {
        String original = "sk-ant-api03-test-key";
        byte[] encrypted = encryptionService.encrypt(original);
        // Tamper with the ciphertext (not the IV)
        encrypted[encrypted.length - 1] ^= 0xFF;
        assertThrows(RuntimeException.class, () -> encryptionService.decrypt(encrypted));
    }
}
