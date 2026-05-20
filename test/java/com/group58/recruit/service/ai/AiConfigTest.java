package com.group58.recruit.service.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.group58.recruit.config.AiConfig;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("AiConfig — load from config.properties")
final class AiConfigTest {

    private String originalUserDir;

    @BeforeEach
    void rememberUserDir() {
        if (originalUserDir == null) {
            originalUserDir = System.getProperty("user.dir");
        }
    }

    @AfterEach
    void restoreUserDir() {
        if (originalUserDir != null) {
            System.setProperty("user.dir", originalUserDir);
        }
    }

    @Test
    @DisplayName("remoteEnabled is false when config file missing")
    void remoteDisabledWhenNoFile(@TempDir Path root) {
        System.setProperty("user.dir", root.toAbsolutePath().normalize().toString());
        AiConfig config = AiConfig.load();
        assertFalse(config.remoteEnabled());
        assertEquals("gpt-4o-mini", config.model());
    }

    @Test
    @DisplayName("loads URL and key from config.properties")
    void loadsFromPropertiesFile(@TempDir Path root) throws IOException {
        System.setProperty("user.dir", root.toAbsolutePath().normalize().toString());
        String content = ""
                + "AI_API_URL=https://example.test/v1/chat/completions\n"
                + "AI_API_KEY=test-secret-key\n"
                + "AI_MODEL=gpt-test\n";
        Files.writeString(root.resolve("config.properties"), content, StandardCharsets.UTF_8);

        AiConfig config = AiConfig.load();

        assertTrue(config.remoteEnabled());
        assertEquals("https://example.test/v1/chat/completions", config.apiUrl().orElseThrow());
        assertEquals("test-secret-key", config.apiKey().orElseThrow());
        assertEquals("gpt-test", config.model());
        assertTrue(config.describeForLog().contains("remote=true"));
    }

    @Test
    @DisplayName("remoteEnabled false when only URL present")
    void incompleteConfigNotRemote(@TempDir Path root) throws IOException {
        System.setProperty("user.dir", root.toAbsolutePath().normalize().toString());
        Files.writeString(root.resolve("config.properties"), "AI_API_URL=https://example.test\n",
                StandardCharsets.UTF_8);

        AiConfig config = AiConfig.load();

        assertFalse(config.remoteEnabled());
    }
}
