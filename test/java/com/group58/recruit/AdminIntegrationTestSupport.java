package com.group58.recruit;

import com.group58.recruit.model.ApplicationStatus;
import com.group58.recruit.model.ModulePosting;
import com.group58.recruit.model.ModuleStatus;
import com.group58.recruit.model.ReassignActionType;
import com.group58.recruit.model.ReassignLog;
import com.group58.recruit.model.RecruitmentApplication;
import com.group58.recruit.model.Role;
import com.group58.recruit.model.TAProfile;
import com.group58.recruit.model.User;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/**
 * Shared temp {@code data/} seeding for Admin integration tests.
 */
public final class AdminIntegrationTestSupport {

    private static String originalUserDir;

    private AdminIntegrationTestSupport() {
    }

    public static void rememberUserDir() {
        if (originalUserDir == null) {
            originalUserDir = System.getProperty("user.dir");
        }
    }

    public static void restoreUserDir() {
        if (originalUserDir != null) {
            System.setProperty("user.dir", originalUserDir);
        }
    }

    public static void useProjectRoot(Path root) throws IOException {
        System.setProperty("user.dir", root.toAbsolutePath().normalize().toString());
    }

    public static void seed(
            Path root,
            List<RecruitmentApplication> applications,
            List<ModulePosting> modules,
            List<TAProfile> profiles,
            List<User> users,
            List<ReassignLog> logs) throws IOException {
        useProjectRoot(root);
        Path data = TAServiceRoleBTestSupport.dataDir(root);
        TAServiceRoleBTestSupport.writeApplications(data, applications);
        TAServiceRoleBTestSupport.writeModules(data, modules);
        TAServiceRoleBTestSupport.writeProfiles(data, profiles);
        TAServiceRoleBTestSupport.writeUsers(data, users);
        TAServiceRoleBTestSupport.writeReassignLogs(data, logs);
    }

    public static ModulePosting module(
            String id,
            String code,
            String name,
            int vacanciesTotal,
            int vacanciesFilled,
            ModuleStatus status,
            String workload,
            String moUserId) {
        ModulePosting m = new ModulePosting();
        m.setModuleId(id);
        m.setModuleCode(code);
        m.setModuleName(name);
        m.setDescription("desc");
        m.setWorkload(workload != null ? workload : "5 hours/week");
        m.setRequirements("req");
        m.setVacanciesTotal(vacanciesTotal);
        m.setVacanciesFilled(vacanciesFilled);
        m.setMoUserId(moUserId != null ? moUserId : "mo-1");
        m.setStatus(status);
        m.setCreatedAt("2026-01-01T00:00:00");
        m.setUpdatedAt("2026-01-01T00:00:00");
        return m;
    }

    public static RecruitmentApplication app(
            String id,
            String taId,
            String moduleId,
            ApplicationStatus status,
            String createdAt) {
        RecruitmentApplication a = new RecruitmentApplication();
        a.setApplicationId(id);
        a.setTaUserId(taId);
        a.setModuleId(moduleId);
        a.setStatus(status);
        a.setCreatedAt(createdAt);
        a.setUpdatedAt(createdAt);
        return a;
    }

    public static User moUser(String qmId, String displayName) {
        User u = new User();
        u.setQmId(qmId);
        u.setPassword("pw");
        u.setRole(Role.MO);
        u.setName(displayName);
        u.setEmail(qmId + "@test.com");
        return u;
    }

    public static TAProfile taProfile(String qmId, String name, boolean allowAdjustment) {
        TAProfile p = new TAProfile();
        p.setProfileId("prof-" + qmId);
        p.setQmId(qmId);
        p.setName(name);
        p.setPhone("01234567890");
        p.setEmail(qmId + "@test.com");
        p.setSkills(List.of("Java"));
        p.setAllowAdjustment(allowAdjustment);
        p.setUpdatedAt("2026-01-01T00:00:00");
        return p;
    }

    public static ReassignLog reassignLog(
            String logId,
            String appId,
            String fromModuleId,
            String toModuleId,
            ReassignActionType type) {
        ReassignLog log = new ReassignLog();
        log.setLogId(logId);
        log.setApplicationId(appId);
        log.setFromModuleId(fromModuleId);
        log.setToModuleId(toModuleId);
        log.setActionType(type);
        log.setAdminUserId("admin-1");
        log.setReason("test");
        log.setCreatedAt("2026-01-01T00:00:00");
        return log;
    }
}
