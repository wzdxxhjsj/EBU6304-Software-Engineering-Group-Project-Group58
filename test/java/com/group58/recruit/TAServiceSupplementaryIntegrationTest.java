package com.group58.recruit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.group58.recruit.model.ApplicationStatus;
import com.group58.recruit.model.ModulePosting;
import com.group58.recruit.model.ModuleStatus;
import com.group58.recruit.model.RecruitmentApplication;
import com.group58.recruit.model.Role;
import com.group58.recruit.model.TAProfile;
import com.group58.recruit.model.User;
import com.group58.recruit.repository.RecruitmentApplicationRepository;
import com.group58.recruit.repository.TAProfileRepository;
import com.group58.recruit.service.TAService;
import com.group58.recruit.service.TAService.AcceptedNotification;
import com.group58.recruit.service.TAService.ApplyResult;
import com.group58.recruit.util.DataFileOpen;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Additional {@link TAService} integration tests: notifications, auto-reject, CV upload, eligibility.
 */
@DisplayName("TAService — notifications, auto-reject, CV, eligibility")
final class TAServiceSupplementaryIntegrationTest {

    private static final String TA = "231229777";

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

    private void useProjectRoot(Path root) {
        System.setProperty("user.dir", root.toAbsolutePath().normalize().toString());
    }

    private static ModulePosting openModule(String id, String code) {
        ModulePosting m = new ModulePosting();
        m.setModuleId(id);
        m.setModuleCode(code);
        m.setModuleName(code + " name");
        m.setDescription("d");
        m.setWorkload("4 hours/week");
        m.setRequirements("r");
        m.setVacanciesTotal(3);
        m.setVacanciesFilled(0);
        m.setMoUserId("mo-1");
        m.setStatus(ModuleStatus.OPEN);
        m.setCreatedAt("2026-01-01T00:00:00");
        m.setUpdatedAt("2026-01-01T00:00:00");
        return m;
    }

    private static RecruitmentApplication app(
            String id,
            String taId,
            String moduleId,
            ApplicationStatus status) {
        RecruitmentApplication a = new RecruitmentApplication();
        a.setApplicationId(id);
        a.setTaUserId(taId);
        a.setModuleId(moduleId);
        a.setStatus(status);
        a.setCreatedAt("2026-01-01T00:00:00");
        a.setUpdatedAt("2026-01-01T00:00:00");
        return a;
    }

    @Nested
    @DisplayName("collectUnreadAcceptedNotifications")
    class Notifications {

        @Test
        void returnsAcceptedAndReassignedOnceThenMarksShown(@TempDir Path root) throws IOException {
            useProjectRoot(root);
            Path data = TAServiceRoleBTestSupport.dataDir(root);
            TAServiceRoleBTestSupport.writeModules(data, List.of(
                    openModule("m1", "COMP1001"),
                    openModule("m2", "COMP1002")));
            RecruitmentApplication accepted = app("a1", TA, "m1", ApplicationStatus.ACCEPTED);
            RecruitmentApplication reassigned = app("a2", TA, "m2", ApplicationStatus.REASSIGNED);
            TAServiceRoleBTestSupport.writeApplications(data, List.of(accepted, reassigned));
            TAServiceRoleBTestSupport.writeProfiles(data, List.of());
            TAServiceRoleBTestSupport.writeUsers(data, List.of());
            TAServiceRoleBTestSupport.writeReassignLogs(data, List.of());

            TAService svc = new TAService();
            List<AcceptedNotification> first = svc.collectUnreadAcceptedNotifications(TA);

            assertEquals(2, first.size());
            assertEquals("COMP1001", first.get(0).getModuleCode());
            assertEquals("COMP1002", first.get(1).getModuleCode());

            assertTrue(svc.collectUnreadAcceptedNotifications(TA).isEmpty());

            List<RecruitmentApplication> saved = new RecruitmentApplicationRepository().findAll();
            for (RecruitmentApplication row : saved) {
                assertNotNull(row.getTaNotificationShownAt());
                assertFalse(row.getTaNotificationShownAt().isBlank());
            }
        }

        @Test
        void blankTaUserIdReturnsEmpty(@TempDir Path root) throws IOException {
            useProjectRoot(root);
            TAServiceRoleBTestSupport.dataDir(root);
            assertTrue(new TAService().collectUnreadAcceptedNotifications("  ").isEmpty());
        }
    }

    @Nested
    @DisplayName("reconcileAutoRejectWhenTaAcceptanceCapReached")
    class AutoReject {

        @Test
        void rejectsSubmittedAndWaitingWhenThreePlacements(@TempDir Path root) throws IOException {
            useProjectRoot(root);
            Path data = TAServiceRoleBTestSupport.dataDir(root);
            TAServiceRoleBTestSupport.writeModules(data, List.of(
                    openModule("m1", "M1"),
                    openModule("m2", "M2"),
                    openModule("m3", "M3"),
                    openModule("m4", "M4")));
            TAServiceRoleBTestSupport.writeApplications(data, List.of(
                    app("p1", TA, "m1", ApplicationStatus.ACCEPTED),
                    app("p2", TA, "m2", ApplicationStatus.REASSIGNED),
                    app("p3", TA, "m3", ApplicationStatus.ACCEPTED),
                    app("pending1", TA, "m4", ApplicationStatus.SUBMITTED),
                    app("pending2", TA, "m1", ApplicationStatus.WAITING_FOR_ASSIGNMENT)));
            TAServiceRoleBTestSupport.writeProfiles(data, List.of());
            TAServiceRoleBTestSupport.writeUsers(data, List.of());
            TAServiceRoleBTestSupport.writeReassignLogs(data, List.of());

            new TAService().reconcileAutoRejectWhenTaAcceptanceCapReached();

            List<RecruitmentApplication> all = new RecruitmentApplicationRepository().findAll();
            RecruitmentApplication submitted = findApp(all, "pending1");
            RecruitmentApplication waiting = findApp(all, "pending2");
            RecruitmentApplication accepted = findApp(all, "p1");

            assertEquals(ApplicationStatus.REJECTED, submitted.getStatus());
            assertEquals("SYSTEM", submitted.getMoDecisionBy());
            assertEquals(ApplicationStatus.REJECTED, waiting.getStatus());
            assertEquals(ApplicationStatus.ACCEPTED, accepted.getStatus());
        }

        @Test
        void noChangeWhenBelowCap(@TempDir Path root) throws IOException {
            useProjectRoot(root);
            Path data = TAServiceRoleBTestSupport.dataDir(root);
            TAServiceRoleBTestSupport.writeModules(data, List.of(openModule("m1", "M1")));
            TAServiceRoleBTestSupport.writeApplications(data, List.of(
                    app("p1", TA, "m1", ApplicationStatus.ACCEPTED),
                    app("pending1", TA, "m1", ApplicationStatus.SUBMITTED)));
            TAServiceRoleBTestSupport.writeProfiles(data, List.of());
            TAServiceRoleBTestSupport.writeUsers(data, List.of());
            TAServiceRoleBTestSupport.writeReassignLogs(data, List.of());

            new TAService().reconcileAutoRejectWhenTaAcceptanceCapReached();

            assertEquals(ApplicationStatus.SUBMITTED, findApp(new RecruitmentApplicationRepository().findAll(), "pending1")
                    .getStatus());
        }

        private static RecruitmentApplication findApp(List<RecruitmentApplication> all, String id) {
            return all.stream().filter(a -> id.equals(a.getApplicationId())).findFirst().orElseThrow();
        }
    }

    @Nested
    @DisplayName("updateCvFilePath")
    class CvUpload {

        @Test
        void copiesPdfAndUpdatesProfile(@TempDir Path root) throws IOException {
            useProjectRoot(root);
            Path data = TAServiceRoleBTestSupport.dataDir(root);
            TAServiceRoleBTestSupport.writeApplications(data, List.of());
            TAServiceRoleBTestSupport.writeModules(data, List.of());
            TAServiceRoleBTestSupport.writeProfiles(data, List.of());
            TAServiceRoleBTestSupport.writeUsers(data, List.of());
            TAServiceRoleBTestSupport.writeReassignLogs(data, List.of());

            Path sourcePdf = root.resolve("upload.pdf");
            Files.writeString(sourcePdf, "%PDF-1.4 test", StandardCharsets.UTF_8);
            User taUser = new User(TA, "pw", Role.TA, "Test TA", "t@test.com");

            ApplyResult result = new TAService().updateCvFilePath(taUser, sourcePdf);

            assertTrue(result.isSuccess(), result.getMessage());
            TAProfile saved = new TAProfileRepository().findAll().stream()
                    .filter(p -> TA.equals(p.getQmId()))
                    .findFirst()
                    .orElseThrow();
            assertNotNull(saved.getCvFilePath());
            assertTrue(saved.getCvFilePath().startsWith("cvs/" + TA + "/"));
            Path onDisk = DataFileOpen.resolveUnderData(saved.getCvFilePath());
            assertNotNull(onDisk);
            assertTrue(Files.isRegularFile(onDisk));
        }

        @Test
        void rejectsNonPdf(@TempDir Path root) throws IOException {
            useProjectRoot(root);
            TAServiceRoleBTestSupport.dataDir(root);
            Path txt = root.resolve("cv.txt");
            Files.writeString(txt, "not pdf", StandardCharsets.UTF_8);
            User taUser = new User(TA, "pw", Role.TA, "Test TA", "t@test.com");

            ApplyResult result = new TAService().updateCvFilePath(taUser, txt);

            assertFalse(result.isSuccess());
            assertTrue(result.getMessage().contains("PDF"));
        }
    }

    @Nested
    @DisplayName("applicationPrerequisiteError / applyEligibilityError")
    class Eligibility {

        @Test
        void prerequisiteFailsWhenNoProfile(@TempDir Path root) throws IOException {
            useProjectRoot(root);
            Path data = TAServiceRoleBTestSupport.dataDir(root);
            TAServiceRoleBTestSupport.writeProfiles(data, List.of());
            TAServiceRoleBTestSupport.writeApplications(data, List.of());
            TAServiceRoleBTestSupport.writeModules(data, List.of(openModule("m1", "COMP1001")));
            TAServiceRoleBTestSupport.writeUsers(data, List.of());
            TAServiceRoleBTestSupport.writeReassignLogs(data, List.of());

            String err = new TAService().applicationPrerequisiteError(TA);

            assertNotNull(err);
            assertTrue(err.contains("profile"));
        }

        @Test
        void prerequisiteFailsWhenCvMissingOnDisk(@TempDir Path root) throws IOException {
            useProjectRoot(root);
            Path data = TAServiceRoleBTestSupport.dataDir(root);
            TAProfile p = new TAProfile();
            p.setProfileId("prof-" + TA);
            p.setQmId(TA);
            p.setName("Test TA");
            p.setPhone("01234567890");
            p.setEmail("ta@test.com");
            p.setSkills(List.of("Java"));
            p.setCvFilePath("cvs/" + TA + "/missing.pdf");
            TAServiceRoleBTestSupport.writeProfiles(data, List.of(p));
            TAServiceRoleBTestSupport.writeApplications(data, List.of());
            TAServiceRoleBTestSupport.writeModules(data, List.of());
            TAServiceRoleBTestSupport.writeUsers(data, List.of());
            TAServiceRoleBTestSupport.writeReassignLogs(data, List.of());

            String err = new TAService().applicationPrerequisiteError(TA);

            assertNotNull(err);
            assertTrue(err.contains("CV"));
        }

        @Test
        void eligibilityNullWhenReady(@TempDir Path root) throws IOException {
            useProjectRoot(root);
            Path data = TAServiceRoleBTestSupport.dataDir(root);
            TAServiceRoleBTestSupport.writeApplyReadyProfile(data, TA);
            TAServiceRoleBTestSupport.writeApplications(data, List.of());
            ModulePosting posting = openModule("m1", "COMP1001");
            TAServiceRoleBTestSupport.writeModules(data, List.of(posting));
            TAServiceRoleBTestSupport.writeUsers(data, List.of());
            TAServiceRoleBTestSupport.writeReassignLogs(data, List.of());

            assertNull(new TAService().applyEligibilityError(TA, posting));
        }

        @Test
        void eligibilityAlreadyApplied(@TempDir Path root) throws IOException {
            useProjectRoot(root);
            Path data = TAServiceRoleBTestSupport.dataDir(root);
            TAServiceRoleBTestSupport.writeApplyReadyProfile(data, TA);
            ModulePosting posting = openModule("m1", "COMP1001");
            TAServiceRoleBTestSupport.writeModules(data, List.of(posting));
            TAServiceRoleBTestSupport.writeApplications(data, List.of(
                    app("existing", TA, "m1", ApplicationStatus.SUBMITTED)));
            TAServiceRoleBTestSupport.writeUsers(data, List.of());
            TAServiceRoleBTestSupport.writeReassignLogs(data, List.of());

            String err = new TAService().applyEligibilityError(TA, posting);

            assertNotNull(err);
            assertTrue(err.contains("already applied"));
        }

        @Test
        void eligibilityClosedModule(@TempDir Path root) throws IOException {
            useProjectRoot(root);
            Path data = TAServiceRoleBTestSupport.dataDir(root);
            TAServiceRoleBTestSupport.writeApplyReadyProfile(data, TA);
            ModulePosting posting = openModule("m1", "COMP1001");
            posting.setStatus(ModuleStatus.CLOSED);
            TAServiceRoleBTestSupport.writeModules(data, List.of(posting));
            TAServiceRoleBTestSupport.writeApplications(data, List.of());
            TAServiceRoleBTestSupport.writeUsers(data, List.of());
            TAServiceRoleBTestSupport.writeReassignLogs(data, List.of());

            String err = new TAService().applyEligibilityError(TA, posting);

            assertNotNull(err);
            assertTrue(err.contains("no longer open"));
        }

        @Test
        void eligibilityMaxFourApplications(@TempDir Path root) throws IOException {
            useProjectRoot(root);
            Path data = TAServiceRoleBTestSupport.dataDir(root);
            TAServiceRoleBTestSupport.writeApplyReadyProfile(data, TA);
            TAServiceRoleBTestSupport.writeModules(data, List.of(
                    openModule("m-new", "NEW"),
                    openModule("m1", "M1"),
                    openModule("m2", "M2"),
                    openModule("m3", "M3"),
                    openModule("m4", "M4")));
            TAServiceRoleBTestSupport.writeApplications(data, List.of(
                    app("a1", TA, "m1", ApplicationStatus.SUBMITTED),
                    app("a2", TA, "m2", ApplicationStatus.SUBMITTED),
                    app("a3", TA, "m3", ApplicationStatus.SUBMITTED),
                    app("a4", TA, "m4", ApplicationStatus.SUBMITTED)));
            TAServiceRoleBTestSupport.writeUsers(data, List.of());
            TAServiceRoleBTestSupport.writeReassignLogs(data, List.of());

            String err = new TAService().applyEligibilityError(TA, openModule("m-new", "NEW"));

            assertNotNull(err);
            assertTrue(err.contains("Maximum 4"));
        }
    }
}
