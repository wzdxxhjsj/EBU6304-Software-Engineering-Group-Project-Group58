package com.group58.recruit.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javax.crypto.SecretKey;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("FieldEncryption — AES-GCM fields")
final class FieldEncryptionTest {

    @Test
    @DisplayName("encrypt and decrypt round-trip")
    void roundTrip() {
        byte[] raw = new byte[32];
        for (int i = 0; i < raw.length; i++) {
            raw[i] = (byte) i;
        }
        SecretKey key = FieldEncryption.keyFromBytes(raw);
        String plain = "ta@bupt.edu.cn";
        String enc = FieldEncryption.encrypt(plain, key);
        assertTrue(FieldEncryption.isEncrypted(enc));
        assertEquals(plain, FieldEncryption.decrypt(enc, key));
    }
}
