package com.group58.recruit.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("PasswordHasher — PBKDF2 storage")
final class PasswordHasherTest {

    @Test
    @DisplayName("hash produces encoded prefix and verify succeeds")
    void hashAndVerify() {
        String stored = PasswordHasher.hash("demo-ta");
        assertTrue(PasswordHasher.isEncoded(stored));
        assertTrue(PasswordHasher.verify("demo-ta", stored));
        assertFalse(PasswordHasher.verify("wrong", stored));
    }

    @Test
    @DisplayName("legacy plaintext still verifies for migration")
    void legacyPlaintext() {
        assertTrue(PasswordHasher.verify("demo-mo", "demo-mo"));
        assertFalse(PasswordHasher.verify("demo-mo", "other"));
    }
}
