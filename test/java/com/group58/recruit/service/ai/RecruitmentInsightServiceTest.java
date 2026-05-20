package com.group58.recruit.service.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.group58.recruit.TAServiceRoleBTestSupport;
import com.group58.recruit.config.AiConfig;
import com.group58.recruit.model.ApplicationStatus;
import com.group58.recruit.model.ModulePosting;
import com.group58.recruit.model.ModuleStatus;
import com.group58.recruit.model.RecruitmentApplication;
import com.group58.recruit.model.TAProfile;
import com.group58.recruit.service.ai.RecruitmentInsightResult.Source;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import com.sun.net.httpserver.HttpServer;
import java.nio.file.Path;

@DisplayName("RecruitmentInsightService — config, workload sum, analyze")
final class RecruitmentInsightServiceTest {

    private String originalUserDir;
    private HttpServer httpServer;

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
        if (httpServer != null) {
            httpServer.stop(0);
            httpServer = null;
        }
    }

    private void useProjectRoot(Path root) {
        System.setProperty("user.dir", root.toAbsolutePath().normalize().toString());
    }

    @Test
    @DisplayName("analyze returns ERROR_NO_CONFIG when API not configured")
    void analyzeNoConfig(@TempDir Path root) throws IOException {
        useProjectRoot(root);
        TAServiceRoleBTestSupport.dataDir(root);
        AiConfig empty = AiConfig.load();
        RecruitmentInsightService svc = new RecruitmentInsightService(empty);

        RecruitmentInsightResult result = svc.analyze(sampleModule(), sampleProfile());

        assertFalse(result.isSuccess());
        assertEquals(Source.ERROR_NO_CONFIG, result.getSource());
        assertTrue(result.getRationale().contains("AI_API_URL"));
    }

    @Test
    @DisplayName("sumAcceptedWeeklyHoursForTaExcluding sums other accepted modules")
    void sumAcceptedWeeklyHours(@TempDir Path root) throws IOException {
        useProjectRoot(root);
        Path data = TAServiceRoleBTestSupport.dataDir(root);
        String ta = "231229999";
        TAServiceRoleBTestSupport.writeModules(data, List.of(
                module("m-a", "A100", "4 hours/week"),
                module("m-b", "B200", "6 hours/week"),
                module("m-c", "C300", "8 hours/week")));
        TAServiceRoleBTestSupport.writeApplications(data, List.of(
                app("a1", ta, "m-a", ApplicationStatus.ACCEPTED),
                app("a2", ta, "m-b", ApplicationStatus.ACCEPTED),
                app("a3", ta, "m-c", ApplicationStatus.SUBMITTED)));
        TAServiceRoleBTestSupport.writeProfiles(data, List.of());
        TAServiceRoleBTestSupport.writeUsers(data, List.of());
        TAServiceRoleBTestSupport.writeReassignLogs(data, List.of());

        RecruitmentInsightService svc = new RecruitmentInsightService(AiConfig.load());
        double hours = svc.sumAcceptedWeeklyHoursForTaExcluding(ta, "m-a");

        assertEquals(6.0, hours, 0.001);
    }

    @Test
    @DisplayName("sum includes REASSIGNED placements")
    void sumIncludesReassigned(@TempDir Path root) throws IOException {
        useProjectRoot(root);
        Path data = TAServiceRoleBTestSupport.dataDir(root);
        String ta = "231229999";
        TAServiceRoleBTestSupport.writeModules(data, List.of(
                module("m-a", "A100", "5 hours/week"),
                module("m-b", "B200", "3 hours/week")));
        TAServiceRoleBTestSupport.writeApplications(data, List.of(
                app("a1", ta, "m-a", ApplicationStatus.REASSIGNED),
                app("a2", ta, "m-b", ApplicationStatus.ACCEPTED)));
        TAServiceRoleBTestSupport.writeProfiles(data, List.of());
        TAServiceRoleBTestSupport.writeUsers(data, List.of());
        TAServiceRoleBTestSupport.writeReassignLogs(data, List.of());

        double hours = new RecruitmentInsightService(AiConfig.load())
                .sumAcceptedWeeklyHoursForTaExcluding(ta, "m-b");

        assertEquals(5.0, hours, 0.001);
    }

    @Test
    @DisplayName("analyze returns REMOTE result when mock API succeeds")
    void analyzeWithMockApi(@TempDir Path root) throws Exception {
        useProjectRoot(root);
        TAServiceRoleBTestSupport.dataDir(root);
        startMockServer(200, openAiBody(
                "{\"matchScore\":88,\"rationale\":\"Strong match\",\"matchedSkills\":[\"Java\"],"
                        + "\"missingHints\":[],\"suggestedSkillsToAdd\":[],\"workloadNote\":\"ok\"}"));
        int port = httpServer.getAddress().getPort();
        java.nio.file.Files.writeString(root.resolve("config.properties"),
                "AI_API_URL=http://127.0.0.1:" + port + "/v1/chat/completions\nAI_API_KEY=sk-test\n",
                StandardCharsets.UTF_8);

        RecruitmentInsightService svc = new RecruitmentInsightService(AiConfig.load());
        RecruitmentInsightResult result = svc.analyze(sampleModule(), sampleProfile());

        assertTrue(result.isSuccess());
        assertEquals(Source.REMOTE, result.getSource());
        assertEquals(88, result.getMatchScore());
        assertEquals(List.of("Java"), result.getMatchedSkills());
    }

    private void startMockServer(int status, String body) throws IOException {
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

    private static ModulePosting sampleModule() {
        ModulePosting m = new ModulePosting();
        m.setModuleId("mod-test");
        m.setModuleCode("COMP1001");
        m.setModuleName("Intro");
        m.setWorkload("4 hours/week");
        m.setRequirements("Java");
        m.setDescription("Basics");
        return m;
    }

    private static TAProfile sampleProfile() {
        TAProfile p = new TAProfile();
        p.setQmId("231225395");
        p.setName("Test TA");
        p.setSkills(List.of("Java", "Teaching"));
        return p;
    }

    private static ModulePosting module(String id, String code, String workload) {
        ModulePosting m = new ModulePosting();
        m.setModuleId(id);
        m.setModuleCode(code);
        m.setModuleName(code);
        m.setWorkload(workload);
        m.setVacanciesTotal(2);
        m.setVacanciesFilled(0);
        m.setMoUserId("mo-1");
        m.setStatus(ModuleStatus.OPEN);
        return m;
    }

    private static RecruitmentApplication app(String id, String ta, String moduleId, ApplicationStatus status) {
        RecruitmentApplication a = new RecruitmentApplication();
        a.setApplicationId(id);
        a.setTaUserId(ta);
        a.setModuleId(moduleId);
        a.setStatus(status);
        a.setCreatedAt("2026-01-01T00:00:00");
        a.setUpdatedAt("2026-01-01T00:00:00");
        return a;
    }
}
