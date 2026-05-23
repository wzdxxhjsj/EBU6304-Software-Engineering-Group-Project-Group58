package com.group58.recruit.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Properties;
import javax.crypto.SecretKey;

import com.group58.recruit.config.AppPaths;

/**
 * Loads the AES data-encryption key from {@code DATA_ENCRYPTION_KEY} (env or {@code config.properties})
 * or creates {@code data/.data-encryption-key} on first run (local only; do not commit).
 */
public final class AppSecrets {

    private static final String KEY_FILE = ".data-encryption-key";
    private static final String ENV_KEY = "DATA_ENCRYPTION_KEY";
    private static final String PROP_KEY = "DATA_ENCRYPTION_KEY";

    private static volatile SecretKey dataKey;

    private AppSecrets() {
    }

    public static SecretKey dataEncryptionKey() {
        SecretKey cached = dataKey;
        if (cached != null) {
            return cached;
        }
        synchronized (AppSecrets.class) {
            if (dataKey == null) {
                dataKey = FieldEncryption.keyFromBytes(loadOrCreateKeyBytes());
            }
            return dataKey;
        }
    }

    /** Ensures a key exists before encrypting persisted fields. */
    public static void ensureDataEncryptionKey() {
        dataEncryptionKey();
    }

    private static byte[] loadOrCreateKeyBytes() {
        String fromEnv = System.getenv(ENV_KEY);
        if (fromEnv != null && !fromEnv.isBlank()) {
            return decodeKey(fromEnv.trim());
        }
        String fromProps = readProperty(PROP_KEY);
        if (fromProps != null && !fromProps.isBlank()) {
            return decodeKey(fromProps.trim());
        }
        Path keyFile = AppPaths.dataDirectory().resolve(KEY_FILE);
        if (Files.isRegularFile(keyFile)) {
            try {
                String line = Files.readString(keyFile, StandardCharsets.UTF_8).trim();
                return decodeKey(line);
            } catch (IOException e) {
                throw new IllegalStateException("Cannot read " + keyFile, e);
            }
        }
        byte[] generated = new byte[32];
        java.security.SecureRandom random = new java.security.SecureRandom();
        random.nextBytes(generated);
        String encoded = Base64.getEncoder().encodeToString(generated);
        try {
            Files.createDirectories(keyFile.getParent());
            Files.writeString(keyFile, encoded + System.lineSeparator(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot write " + keyFile, e);
        }
        return generated;
    }

    private static String readProperty(String name) {
        Path path = Path.of(System.getProperty("user.dir"), "config.properties");
        if (!Files.isRegularFile(path)) {
            return null;
        }
        Properties props = new Properties();
        try (var reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            props.load(reader);
            return props.getProperty(name);
        } catch (IOException e) {
            return null;
        }
    }

    private static byte[] decodeKey(String base64) {
        byte[] raw = Base64.getDecoder().decode(base64);
        if (raw.length != 32) {
            throw new IllegalArgumentException("DATA_ENCRYPTION_KEY must decode to 32 bytes");
        }
        return raw;
    }
}
