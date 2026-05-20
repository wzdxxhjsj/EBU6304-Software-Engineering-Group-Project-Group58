package com.group58.recruit.service.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.group58.recruit.config.AiConfig;
import com.group58.recruit.service.ai.RemoteRecruitmentInsightClient.RemoteInsightPayload;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import com.sun.net.httpserver.HttpServer;

@DisplayName("RemoteRecruitmentInsightClient — JSON parsing and HTTP")
final class RemoteRecruitmentInsightClientTest {

    private String originalUserDir;
    private HttpServer httpServer;

    @BeforeEach
    void rememberUserDir() {
        if (originalUserDir == null) {
            originalUserDir = System.getProperty("user.dir");
        }
    }

    @AfterEach
    void restoreUserDir() throws Exception {
        if (originalUserDir != null) {
            System.setProperty("user.dir", originalUserDir);
        }
        stopServer();
    }

    private void stopServer() {
        if (httpServer != null) {
            httpServer.stop(0);
            httpServer = null;
        }
    }

    private AiConfig configWithEndpoint(String url, String key) throws IOException {
        java.nio.file.Path root = java.nio.file.Files.createTempDirectory("ai-config-");
        System.setProperty("user.dir", root.toAbsolutePath().normalize().toString());
        String content = "AI_API_URL=" + url + "\nAI_API_KEY=" + key + "\n";
        java.nio.file.Files.writeString(root.resolve("config.properties"), content, StandardCharsets.UTF_8);
        return AiConfig.load();
    }

    @Nested
    @DisplayName("RemoteInsightPayload.fromJson")
    class PayloadParsing {

        @Test
        void parsesValidObject() {
            JsonObject obj = new JsonObject();
            obj.addProperty("matchScore", 82);
            obj.addProperty("rationale", "Strong Java overlap.");
            obj.addProperty("workloadNote", "Within limits.");
            obj.add("matchedSkills", com.google.gson.JsonParser.parseString("[\"Java\",\"Teaching\"]").getAsJsonArray());
            obj.add("missingHints", com.google.gson.JsonParser.parseString("[\"Networks\"]").getAsJsonArray());
            obj.add("suggestedSkillsToAdd", com.google.gson.JsonParser.parseString("[\"TCP/IP\"]").getAsJsonArray());

            RemoteInsightPayload p = RemoteInsightPayload.fromJson(obj);

            assertEquals(82, p.getMatchScore());
            assertEquals(82, p.clampedMatchScore());
            assertEquals("Strong Java overlap.", p.getRationale());
            assertEquals(List.of("Java", "Teaching"), p.getMatchedSkills());
            assertEquals(List.of("Networks"), p.getMissingHints());
            assertEquals(List.of("TCP/IP"), p.getSuggestedSkillsToAdd());
            assertEquals("Within limits.", p.getWorkloadNote());
        }

        @Test
        void clampedMatchScoreClampsAbove100() {
            JsonObject obj = new JsonObject();
            obj.addProperty("matchScore", 150);
            RemoteInsightPayload p = RemoteInsightPayload.fromJson(obj);
            assertEquals(100, p.clampedMatchScore());
        }

        @Test
        void missingMatchScoreReturnsNegativeClamped() {
            JsonObject obj = new JsonObject();
            obj.addProperty("rationale", "no score");
            RemoteInsightPayload p = RemoteInsightPayload.fromJson(obj);
            assertEquals(-1, p.clampedMatchScore());
        }

        @Test
        void stripsMarkdownFenceFromAssistantContent() throws Exception {
            startMockServer(200, openAiBody(
                    "```json\n{\"matchScore\":70,\"rationale\":\"ok\",\"matchedSkills\":[],"
                            + "\"missingHints\":[],\"suggestedSkillsToAdd\":[],\"workloadNote\":\"\"}\n```"));
            AiConfig cfg = configWithEndpoint(
                    "http://127.0.0.1:" + httpServer.getAddress().getPort() + "/v1/chat/completions",
                    "test-key");
            Optional<RemoteInsightPayload> opt = new RemoteRecruitmentInsightClient(cfg).complete("user prompt");
            assertTrue(opt.isPresent());
            assertEquals(70, opt.get().clampedMatchScore());
        }
    }

    @Test
    @DisplayName("complete returns empty when remote not configured")
    void completeWhenDisabled() throws IOException, InterruptedException {
        java.nio.file.Path root = java.nio.file.Files.createTempDirectory("ai-off-");
        System.setProperty("user.dir", root.toAbsolutePath().normalize().toString());
        Optional<RemoteInsightPayload> opt = new RemoteRecruitmentInsightClient(AiConfig.load()).complete("x");
        assertFalse(opt.isPresent());
    }

    @Test
    @DisplayName("complete parses OpenAI-style response from local mock server")
    void completeWithMockHttp() throws Exception {
        String assistantJson = "{\"matchScore\":75,\"rationale\":\"Good fit\",\"matchedSkills\":[\"Java\"],"
                + "\"missingHints\":[\"OS\"],\"suggestedSkillsToAdd\":[\"Linux\"],\"workloadNote\":\"8h ok\"}";
        startMockServer(200, openAiBody(assistantJson));
        int port = httpServer.getAddress().getPort();
        AiConfig cfg = configWithEndpoint("http://127.0.0.1:" + port + "/v1/chat/completions", "sk-test");

        Optional<RemoteInsightPayload> opt = new RemoteRecruitmentInsightClient(cfg).complete("assess TA");

        assertTrue(opt.isPresent());
        assertEquals(75, opt.get().clampedMatchScore());
        assertEquals("Good fit", opt.get().getRationale());
        assertEquals(List.of("Java"), opt.get().getMatchedSkills());
    }

    @Test
    @DisplayName("complete throws on HTTP error status")
    void completeHttpError() throws Exception {
        startMockServer(503, "{\"error\":\"unavailable\"}");
        int port = httpServer.getAddress().getPort();
        AiConfig cfg = configWithEndpoint("http://127.0.0.1:" + port + "/v1/chat/completions", "sk-test");

        try {
            new RemoteRecruitmentInsightClient(cfg).complete("x");
            assertFalse(true, "expected IOException");
        } catch (IOException ex) {
            assertTrue(ex.getMessage().contains("HTTP 503"));
        }
    }

    private void startMockServer(int status, String body) throws IOException {
        stopServer();
        httpServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        httpServer.createContext("/v1/chat/completions", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
            exchange.close();
        });
        httpServer.setExecutor(Executors.newCachedThreadPool());
        httpServer.start();
    }

    private static String openAiBody(String assistantContent) {
        String escaped = assistantContent.replace("\\", "\\\\").replace("\"", "\\\"");
        return "{\"choices\":[{\"message\":{\"content\":\"" + escaped + "\"}}]}";
    }
}
