package com.group58.recruit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.group58.recruit.model.ApplicationStatus;
import com.group58.recruit.model.ModuleStatus;
import com.group58.recruit.model.ReassignActionType;
import com.group58.recruit.service.AdminDashboardDataService;
import com.group58.recruit.service.AdminDashboardDataService.AttentionRow;
import com.group58.recruit.service.AdminDashboardDataService.DashboardStats;
import com.group58.recruit.service.AdminDashboardDataService.RiskAlertRow;
import com.group58.recruit.service.AdminDashboardDataService.StudentHoursRow;
import com.group58.recruit.service.AdminService;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Admin — {@link AdminDashboardDataService} KPI / Analyse aggregations (temp data/).
 */
@DisplayName("Admin — AdminDashboardDataService (temp data/)")
final class AdminDashboardDataServiceIntegrationTest {

    private static final String TA_BUSY = "ta-busy";
    private static final String TA_WAIT = "ta-wait";

    @BeforeEach
    void rememberUserDir() {
        AdminIntegrationTestSupport.rememberUserDir();
    }

    @AfterEach
    void restoreUserDir() {
        AdminIntegrationTestSupport.restoreUserDir();
    }

    private AdminDashboardDataService service() {
        return new AdminDashboardDataService(new AdminService());
    }

    @Test
    void constructorRejectsNullAdminService() {
        assertThrows(IllegalArgumentException.class, () -> new AdminDashboardDataService(null));
    }

    @Nested
    @DisplayName("loadStats")
    class Stats {

        @Test
        void aggregatesModuleApplicationAndPendingCounts(@TempDir Path root) throws Exception {
            AdminIntegrationTestSupport.seed(
                    root,
                    List.of(
                            AdminIntegrationTestSupport.app(
                                    "a1", TA_WAIT, "m-open", ApplicationStatus.WAITING_FOR_ASSIGNMENT, "2026-01-01T00:00:00"),
                            AdminIntegrationTestSupport.app(
                                    "a2", "ta-2", "m-open", ApplicationStatus.SUBMITTED, "2026-01-02T00:00:00"),
                            AdminIntegrationTestSupport.app(
                                    "a3", TA_BUSY, "m-done", ApplicationStatus.ACCEPTED, "2026-01-03T00:00:00")),
                    List.of(
                            AdminIntegrationTestSupport.module(
                                    "m-open", "OPEN", "Open", 3, 1, ModuleStatus.OPEN, "5 hours/week", "mo-1"),
                            AdminIntegrationTestSupport.module(
                                    "m-done", "DONE", "Done", 2, 2, ModuleStatus.FINISHED, "8 hours/week", "mo-1")),
                    List.of(AdminIntegrationTestSupport.taProfile(TA_WAIT, "Wait", true)),
                    List.of(),
                    List.of());

            DashboardStats stats = service().loadStats();

            assertEquals(2, stats.getModuleCount());
            assertEquals(1, stats.getOpenModuleCount());
            assertEquals(3, stats.getApplicationCount());
            assertEquals(1, stats.getPendingAdjustmentCount());
        }
    }

    @Nested
    @DisplayName("approximateWeeklyReassignCounts")
    class WeeklyBuckets {

        @Test
        void distributesReassignTotalAcrossBuckets(@TempDir Path root) throws Exception {
            AdminIntegrationTestSupport.seed(
                    root,
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of(
                            AdminIntegrationTestSupport.reassignLog(
                                    "l1", "a1", "m1", "m2", ReassignActionType.REASSIGN),
                            AdminIntegrationTestSupport.reassignLog(
                                    "l2", "a2", "m1", "m2", ReassignActionType.REASSIGN),
                            AdminIntegrationTestSupport.reassignLog(
                                    "l3", "a3", "m1", "m2", ReassignActionType.REASSIGN),
                            AdminIntegrationTestSupport.reassignLog(
                                    "l4", "a4", "m1", "m2", ReassignActionType.REASSIGN),
                            AdminIntegrationTestSupport.reassignLog(
                                    "l5", "a5", "m1", "m2", ReassignActionType.REASSIGN),
                            AdminIntegrationTestSupport.reassignLog(
                                    "l6", "a6", "m1", null, ReassignActionType.FINAL_REJECT)));

            List<Long> buckets = service().approximateWeeklyReassignCounts(4);

            assertEquals(4, buckets.size());
            assertEquals(5L, buckets.stream().mapToLong(Long::longValue).sum());
            assertEquals(2L, buckets.get(0));
            assertEquals(1L, buckets.get(1));
            assertEquals(1L, buckets.get(2));
            assertEquals(1L, buckets.get(3));
        }

        @Test
        void zeroBucketsWhenNoReassignLogs(@TempDir Path root) throws Exception {
            AdminIntegrationTestSupport.seed(
                    root,
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of());

            List<Long> buckets = service().approximateWeeklyReassignCounts(3);

            assertEquals(3, buckets.size());
            assertTrue(buckets.stream().allMatch(v -> v == 0L));
        }
    }

    @Nested
    @DisplayName("listStudentWeeklyHoursRanking")
    class StudentHours {

        @Test
        void sumsAcceptedPlacementsPerTaSortedDescending(@TempDir Path root) throws Exception {
            AdminIntegrationTestSupport.seed(
                    root,
                    List.of(
                            AdminIntegrationTestSupport.app(
                                    "a1", TA_BUSY, "m-a", ApplicationStatus.ACCEPTED, "2026-01-01T00:00:00"),
                            AdminIntegrationTestSupport.app(
                                    "a2", TA_BUSY, "m-b", ApplicationStatus.ACCEPTED, "2026-01-02T00:00:00"),
                            AdminIntegrationTestSupport.app(
                                    "a3", "ta-light", "m-c", ApplicationStatus.ACCEPTED, "2026-01-03T00:00:00")),
                    List.of(
                            AdminIntegrationTestSupport.module(
                                    "m-a", "A", "A", 1, 1, ModuleStatus.FINISHED, "10 hours/week", "mo-1"),
                            AdminIntegrationTestSupport.module(
                                    "m-b", "B", "B", 1, 1, ModuleStatus.FINISHED, "8 hours/week", "mo-1"),
                            AdminIntegrationTestSupport.module(
                                    "m-c", "C", "C", 1, 1, ModuleStatus.FINISHED, "4 hours/week", "mo-1")),
                    List.of(AdminIntegrationTestSupport.taProfile(TA_BUSY, "Busy Student", true)),
                    List.of(),
                    List.of());

            List<StudentHoursRow> ranking = service().listStudentWeeklyHoursRanking();

            assertEquals(2, ranking.size());
            StudentHoursRow top = ranking.get(0);
            assertEquals(TA_BUSY, top.getTaUserId());
            assertEquals("Busy Student", top.getDisplayName());
            assertEquals(18.0, top.getWeeklyHours(), 0.01);
            assertEquals(2, top.getModuleCount());
            assertEquals("ta-light", ranking.get(1).getTaUserId());
            assertEquals(4.0, ranking.get(1).getWeeklyHours(), 0.01);
        }
    }

    @Nested
    @DisplayName("listRiskAlerts")
    class RiskAlerts {

        @Test
        void emitsLowFillWaitlistAndReviewBacklog(@TempDir Path root) throws Exception {
            AdminIntegrationTestSupport.seed(
                    root,
                    List.of(
                            AdminIntegrationTestSupport.app(
                                    "w1", TA_WAIT, "m-low", ApplicationStatus.WAITING_FOR_ASSIGNMENT, "2026-01-01T00:00:00"),
                            AdminIntegrationTestSupport.app(
                                    "w2", "ta-2", "m-low", ApplicationStatus.WAITING_FOR_ASSIGNMENT, "2026-01-02T00:00:00"),
                            AdminIntegrationTestSupport.app(
                                    "s1", "ta-3", "m-low", ApplicationStatus.SUBMITTED, "2026-01-03T00:00:00"),
                            AdminIntegrationTestSupport.app(
                                    "s2", "ta-4", "m-low", ApplicationStatus.SUBMITTED, "2026-01-04T00:00:00"),
                            AdminIntegrationTestSupport.app(
                                    "s3", "ta-5", "m-low", ApplicationStatus.SUBMITTED, "2026-01-05T00:00:00")),
                    List.of(AdminIntegrationTestSupport.module(
                            "m-low", "LOW", "Low fill", 3, 0, ModuleStatus.OPEN, "5 hours/week", "mo-1")),
                    List.of(AdminIntegrationTestSupport.taProfile(TA_WAIT, "W", true)),
                    List.of(AdminIntegrationTestSupport.moUser("mo-1", "Alice MO")),
                    List.of());

            List<RiskAlertRow> alerts = service().listRiskAlerts();

            assertTrue(alerts.stream().anyMatch(a -> "Low fill rate".equals(a.getTitle())));
            assertTrue(alerts.stream().anyMatch(a -> "Long waitlist".equals(a.getTitle())));
            assertTrue(alerts.stream().anyMatch(a -> "Review backlog".equals(a.getTitle())));
            RiskAlertRow backlog = alerts.stream()
                    .filter(a -> "Review backlog".equals(a.getTitle()))
                    .findFirst()
                    .orElseThrow();
            assertTrue(backlog.getDescription().contains("Alice MO"));
            assertTrue(backlog.getDescription().contains("3"));
        }

        @Test
        void highTaWorkloadAlertWhenAcceptedHoursExceedThreshold(@TempDir Path root) throws Exception {
            AdminIntegrationTestSupport.seed(
                    root,
                    List.of(AdminIntegrationTestSupport.app(
                            "a1", TA_BUSY, "m-heavy", ApplicationStatus.ACCEPTED, "2026-01-01T00:00:00")),
                    List.of(AdminIntegrationTestSupport.module(
                            "m-heavy", "HVY", "Heavy", 1, 1, ModuleStatus.FINISHED, "14 hours/week", "mo-1")),
                    List.of(AdminIntegrationTestSupport.taProfile(TA_BUSY, "Heavy TA", true)),
                    List.of(),
                    List.of());

            List<RiskAlertRow> alerts = service().listRiskAlerts();

            RiskAlertRow workload = alerts.stream()
                    .filter(a -> "High TA workload".equals(a.getTitle()))
                    .findFirst()
                    .orElseThrow();
            assertEquals("high", workload.getSeverity());
            assertTrue(workload.getDescription().contains("Heavy TA"));
            assertTrue(workload.getDescription().contains("14"));
        }
    }

    @Nested
    @DisplayName("listAttentionRows")
    class Attention {

        @Test
        void includesWaitingAdjustmentAndMoBacklogRows(@TempDir Path root) throws Exception {
            AdminIntegrationTestSupport.seed(
                    root,
                    List.of(
                            AdminIntegrationTestSupport.app(
                                    "w1", TA_WAIT, "m-open", ApplicationStatus.WAITING_FOR_ASSIGNMENT, "2026-01-01T00:00:00"),
                            AdminIntegrationTestSupport.app(
                                    "s1", "ta-sub", "m-open", ApplicationStatus.SUBMITTED, "2026-01-02T00:00:00"),
                            AdminIntegrationTestSupport.app(
                                    "s2", "ta-sub2", "m-open", ApplicationStatus.SUBMITTED, "2026-01-03T00:00:00")),
                    List.of(AdminIntegrationTestSupport.module(
                            "m-open", "OPEN", "Open mod", 3, 0, ModuleStatus.OPEN, "5 hours/week", "mo-1")),
                    List.of(AdminIntegrationTestSupport.taProfile(TA_WAIT, "Wait TA", true)),
                    List.of(AdminIntegrationTestSupport.moUser("mo-1", "Alice MO")),
                    List.of());

            List<AttentionRow> rows = service().listAttentionRows();

            assertFalse(rows.isEmpty());
            assertTrue(rows.stream().anyMatch(r ->
                    r.getIssue() != null && r.getIssue().contains("Waiting for adjustment")));
            assertTrue(rows.stream().anyMatch(r ->
                    r.getIssue() != null && r.getIssue().contains("MO review backlog")));
            AttentionRow backlog = rows.stream()
                    .filter(r -> r.getIssue() != null && r.getIssue().contains("MO review backlog"))
                    .findFirst()
                    .orElseThrow();
            assertEquals("OPEN - Open mod", backlog.getModule());
            assertEquals("2", backlog.getWaitlist());
        }
    }
}
