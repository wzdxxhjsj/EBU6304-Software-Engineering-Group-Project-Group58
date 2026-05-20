package com.group58.recruit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.group58.recruit.model.ApplicationStatus;
import com.group58.recruit.model.ModulePosting;
import com.group58.recruit.model.ModuleStatus;
import com.group58.recruit.model.ReassignActionType;
import com.group58.recruit.model.TAProfile;
import com.group58.recruit.service.AdminService;
import com.group58.recruit.service.AdminService.AdjustmentFlowEdge;
import com.group58.recruit.service.AdminService.ApplicantFilter;
import com.group58.recruit.service.AdminService.ApplicationCardRow;
import com.group58.recruit.service.AdminService.CourseCardRow;
import com.group58.recruit.service.AdminService.CourseFilter;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Admin — read-only {@link AdminService} queries used by Overview / Analyse UI.
 */
@DisplayName("Admin — AdminService read-side (temp data/)")
final class AdminServiceReadSideIntegrationTest {

    private static final String TA_WAIT = "ta-wait";
    private static final String TA_NO_ADJ = "ta-no-adj";
    private static final String TA_SUB = "ta-sub";

    @BeforeEach
    void rememberUserDir() {
        AdminIntegrationTestSupport.rememberUserDir();
    }

    @AfterEach
    void restoreUserDir() {
        AdminIntegrationTestSupport.restoreUserDir();
    }

    @Nested
    @DisplayName("listCourseRecruitment")
    class CourseRecruitment {

        @Test
        void allListsSortedWithRemainingAndStatusText(@TempDir Path root) throws Exception {
            AdminIntegrationTestSupport.seed(
                    root,
                    List.of(),
                    List.of(
                            AdminIntegrationTestSupport.module(
                                    "m-open", "BBB", "Open course", 3, 1, ModuleStatus.OPEN, null, "mo-1"),
                            AdminIntegrationTestSupport.module(
                                    "m-done", "AAA", "Done course", 3, 3, ModuleStatus.FINISHED, null, "mo-1")),
                    List.of(),
                    List.of(AdminIntegrationTestSupport.moUser("mo-1", "Module Owner One")),
                    List.of());

            List<CourseCardRow> all = new AdminService().listCourseRecruitment(CourseFilter.ALL);

            assertEquals(2, all.size());
            assertEquals("AAA", all.get(0).getModule().getModuleCode());
            assertEquals("BBB", all.get(1).getModule().getModuleCode());

            CourseCardRow open = all.stream()
                    .filter(r -> "m-open".equals(r.getModule().getModuleId()))
                    .findFirst()
                    .orElseThrow();
            assertEquals(2, open.getRemaining());
            assertEquals("Two spots remaining", open.getRecruitmentStatusText());
            assertEquals("Module Owner One", open.getMoDisplayName());

            CourseCardRow done = all.stream()
                    .filter(r -> "m-done".equals(r.getModule().getModuleId()))
                    .findFirst()
                    .orElseThrow();
            assertEquals(0, done.getRemaining());
            assertEquals("Recruitment completed", done.getRecruitmentStatusText());
        }

        @Test
        void finishedAndUnfinishedFilters(@TempDir Path root) throws Exception {
            AdminIntegrationTestSupport.seed(
                    root,
                    List.of(),
                    List.of(
                            AdminIntegrationTestSupport.module(
                                    "m-open", "O", "Open", 3, 0, ModuleStatus.OPEN, null, "mo-1"),
                            AdminIntegrationTestSupport.module(
                                    "m-done", "D", "Done", 2, 2, ModuleStatus.OPEN, null, "mo-1")),
                    List.of(),
                    List.of(),
                    List.of());

            List<CourseCardRow> finished = new AdminService().listCourseRecruitment(CourseFilter.FINISHED);
            List<CourseCardRow> unfinished = new AdminService().listCourseRecruitment(CourseFilter.UNFINISHED);

            assertEquals(1, finished.size());
            assertEquals("m-done", finished.get(0).getModule().getModuleId());
            assertEquals(1, unfinished.size());
            assertEquals("m-open", unfinished.get(0).getModule().getModuleId());
        }
    }

    @Nested
    @DisplayName("listApplicantDashboard")
    class ApplicantDashboard {

        @Test
        void allReturnsEveryApplicationWithDisplayFields(@TempDir Path root) throws Exception {
            AdminIntegrationTestSupport.seed(
                    root,
                    List.of(
                            AdminIntegrationTestSupport.app(
                                    "a1", TA_SUB, "m1", ApplicationStatus.SUBMITTED, "2026-01-01T00:00:00"),
                            AdminIntegrationTestSupport.app(
                                    "a2", TA_WAIT, "m1", ApplicationStatus.WAITING_FOR_ASSIGNMENT, "2026-01-02T00:00:00"),
                            AdminIntegrationTestSupport.app(
                                    "a3", TA_NO_ADJ, "m1", ApplicationStatus.WAITING_FOR_ASSIGNMENT, "2026-01-03T00:00:00")),
                    List.of(AdminIntegrationTestSupport.module(
                            "m1", "M1", "One", 3, 0, ModuleStatus.OPEN, null, "mo-1")),
                    List.of(
                            AdminIntegrationTestSupport.taProfile(TA_WAIT, "Waiting TA", true),
                            AdminIntegrationTestSupport.taProfile(TA_NO_ADJ, "No Adj TA", false),
                            AdminIntegrationTestSupport.taProfile(TA_SUB, "Submitted TA", true)),
                    List.of(),
                    List.of());

            List<ApplicationCardRow> rows =
                    new AdminService().listApplicantDashboard(ApplicantFilter.ALL);

            assertEquals(3, rows.size());
            ApplicationCardRow waiting = rows.stream()
                    .filter(r -> "a2".equals(r.getApplicationId()))
                    .findFirst()
                    .orElseThrow();
            assertEquals("Waiting TA", waiting.getTaDisplayName());
            assertEquals("M1", waiting.getModuleCode());
            assertTrue(waiting.isAllowAdjustment());
            assertEquals(ApplicationStatus.WAITING_FOR_ASSIGNMENT, waiting.getStatus());
        }

        @Test
        void waitingFilterOnlyIncludesWaitingWithAdjustmentAllowed(@TempDir Path root) throws Exception {
            AdminIntegrationTestSupport.seed(
                    root,
                    List.of(
                            AdminIntegrationTestSupport.app(
                                    "a-wait", TA_WAIT, "m1", ApplicationStatus.WAITING_FOR_ASSIGNMENT, "2026-01-01T00:00:00"),
                            AdminIntegrationTestSupport.app(
                                    "a-no-adj", TA_NO_ADJ, "m1", ApplicationStatus.WAITING_FOR_ASSIGNMENT, "2026-01-02T00:00:00"),
                            AdminIntegrationTestSupport.app(
                                    "a-sub", TA_SUB, "m1", ApplicationStatus.SUBMITTED, "2026-01-03T00:00:00")),
                    List.of(AdminIntegrationTestSupport.module(
                            "m1", "M1", "One", 3, 0, ModuleStatus.OPEN, null, "mo-1")),
                    List.of(
                            AdminIntegrationTestSupport.taProfile(TA_WAIT, "W", true),
                            AdminIntegrationTestSupport.taProfile(TA_NO_ADJ, "N", false),
                            AdminIntegrationTestSupport.taProfile(TA_SUB, "S", true)),
                    List.of(),
                    List.of());

            List<ApplicationCardRow> waiting =
                    new AdminService().listApplicantDashboard(ApplicantFilter.WAITING_FOR_ADJUSTMENT);

            assertEquals(1, waiting.size());
            assertEquals("a-wait", waiting.get(0).getApplicationId());
        }
    }

    @Nested
    @DisplayName("reassign logs and MO summaries")
    class AnalyticsReadModels {

        @Test
        void countReassignLogsByActionType(@TempDir Path root) throws Exception {
            AdminIntegrationTestSupport.seed(
                    root,
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of(
                            AdminIntegrationTestSupport.reassignLog(
                                    "l1", "a1", "m-from", "m-to", ReassignActionType.REASSIGN),
                            AdminIntegrationTestSupport.reassignLog(
                                    "l2", "a2", "m-from", "m-to", ReassignActionType.REASSIGN),
                            AdminIntegrationTestSupport.reassignLog(
                                    "l3", "a3", "m-from", null, ReassignActionType.FINAL_REJECT)));

            Map<ReassignActionType, Long> counts = new AdminService().countReassignLogsByActionType();

            assertEquals(2L, counts.get(ReassignActionType.REASSIGN));
            assertEquals(1L, counts.get(ReassignActionType.FINAL_REJECT));
        }

        @Test
        void listAdjustmentFlowEdgesAggregatesReassignOnly(@TempDir Path root) throws Exception {
            AdminIntegrationTestSupport.seed(
                    root,
                    List.of(),
                    List.of(
                            AdminIntegrationTestSupport.module(
                                    "m-from", "FROM", "From", 3, 0, ModuleStatus.OPEN, null, "mo-1"),
                            AdminIntegrationTestSupport.module(
                                    "m-to", "TO", "To", 3, 0, ModuleStatus.OPEN, null, "mo-1")),
                    List.of(),
                    List.of(),
                    List.of(
                            AdminIntegrationTestSupport.reassignLog(
                                    "l1", "a1", "m-from", "m-to", ReassignActionType.REASSIGN),
                            AdminIntegrationTestSupport.reassignLog(
                                    "l2", "a2", "m-from", "m-to", ReassignActionType.REASSIGN),
                            AdminIntegrationTestSupport.reassignLog(
                                    "l3", "a3", "m-from", null, ReassignActionType.FINAL_REJECT)));

            List<AdjustmentFlowEdge> edges = new AdminService().listAdjustmentFlowEdges();

            assertEquals(1, edges.size());
            AdjustmentFlowEdge edge = edges.get(0);
            assertEquals("m-from", edge.getFromModuleId());
            assertEquals("m-to", edge.getToModuleId());
            assertEquals(2, edge.getCount());
            assertEquals("FROM - From", edge.getFromLabel());
            assertEquals("TO - To", edge.getToLabel());
        }

        @Test
        void listMoPendingSubmittedSummaryLinesGroupsByMo(@TempDir Path root) throws Exception {
            AdminIntegrationTestSupport.seed(
                    root,
                    List.of(
                            AdminIntegrationTestSupport.app(
                                    "s1", TA_SUB, "m-a", ApplicationStatus.SUBMITTED, "2026-01-01T00:00:00"),
                            AdminIntegrationTestSupport.app(
                                    "s2", "ta-2", "m-a", ApplicationStatus.SUBMITTED, "2026-01-02T00:00:00"),
                            AdminIntegrationTestSupport.app(
                                    "s3", "ta-3", "m-b", ApplicationStatus.SUBMITTED, "2026-01-03T00:00:00"),
                            AdminIntegrationTestSupport.app(
                                    "w1", TA_WAIT, "m-b", ApplicationStatus.WAITING_FOR_ASSIGNMENT, "2026-01-04T00:00:00")),
                    List.of(
                            AdminIntegrationTestSupport.module(
                                    "m-a", "CODE-A", "A", 3, 0, ModuleStatus.OPEN, null, "mo-1"),
                            AdminIntegrationTestSupport.module(
                                    "m-b", "CODE-B", "B", 3, 0, ModuleStatus.OPEN, null, "mo-2")),
                    List.of(),
                    List.of(
                            AdminIntegrationTestSupport.moUser("mo-1", "Alice MO"),
                            AdminIntegrationTestSupport.moUser("mo-2", "Bob MO")),
                    List.of());

            List<String> lines = new AdminService().listMoPendingSubmittedSummaryLines();

            assertEquals(2, lines.size());
            assertTrue(lines.get(0).contains("Alice MO"));
            assertTrue(lines.get(0).contains("mo-1"));
            assertTrue(lines.get(0).contains("CODE-A (2)"));
            assertTrue(lines.get(1).contains("Bob MO"));
            assertTrue(lines.get(1).contains("CODE-B (1)"));
        }
    }

    @Nested
    @DisplayName("insight pickers")
    class InsightLists {

        @Test
        void listAllModulesForInsightSortedByCode(@TempDir Path root) throws Exception {
            AdminIntegrationTestSupport.seed(
                    root,
                    List.of(),
                    List.of(
                            AdminIntegrationTestSupport.module(
                                    "m-z", "ZZZ", "Z", 1, 0, ModuleStatus.OPEN, null, "mo-1"),
                            AdminIntegrationTestSupport.module(
                                    "m-a", "AAA", "A", 1, 0, ModuleStatus.OPEN, null, "mo-1")),
                    List.of(),
                    List.of(),
                    List.of());

            List<ModulePosting> modules = new AdminService().listAllModulesForInsight();

            assertEquals(2, modules.size());
            assertEquals("AAA", modules.get(0).getModuleCode());
            assertEquals("ZZZ", modules.get(1).getModuleCode());
        }

        @Test
        void listAllTaProfilesForInsightSortedByDisplayName(@TempDir Path root) throws Exception {
            AdminIntegrationTestSupport.seed(
                    root,
                    List.of(),
                    List.of(),
                    List.of(
                            AdminIntegrationTestSupport.taProfile("ta-z", "Zulu", true),
                            AdminIntegrationTestSupport.taProfile("ta-a", "Alpha", true)),
                    List.of(),
                    List.of());

            List<TAProfile> profiles = new AdminService().listAllTaProfilesForInsight();

            assertEquals(2, profiles.size());
            assertEquals("Alpha", profiles.get(0).getName());
            assertEquals("Zulu", profiles.get(1).getName());
        }
    }
}
