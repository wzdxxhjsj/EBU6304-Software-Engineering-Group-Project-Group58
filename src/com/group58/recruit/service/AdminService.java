package com.group58.recruit.service;

import com.group58.recruit.model.ApplicationStatus;
import com.group58.recruit.model.ModulePosting;
import com.group58.recruit.model.ModuleStatus;
import com.group58.recruit.model.ReassignActionType;
import com.group58.recruit.model.ReassignLog;
import com.group58.recruit.model.RecruitmentApplication;
import com.group58.recruit.model.TAProfile;
import com.group58.recruit.model.User;
import com.group58.recruit.repository.ModulePostingRepository;
import com.group58.recruit.repository.ReassignLogRepository;
import com.group58.recruit.repository.RecruitmentApplicationRepository;
import com.group58.recruit.repository.TAProfileRepository;
import com.group58.recruit.repository.UserRepository;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Admin-side business logic: course recruitment dashboard and TA reassignment.
 *
 * This service exposes methods used by the Admin UI to build dashboard
 * summaries, compute reassignable targets, and perform admin-driven
 * reassignments or final rejects. It is intentionally UI-agnostic.
 */
public final class AdminService {

    /** Creates a service backed by the default JSON repositories. */
    public AdminService() {
    }

    /**
     * Filter options for course listing operations used by the admin dashboard.
     */
    public enum CourseFilter {
        /** All modules regardless of recruitment status. */
        ALL,
        /** Modules whose recruitment has finished. */
        FINISHED,
        /** Modules still open for recruitment. */
        UNFINISHED
    }

    /**
     * Filter options for applicant listing operations used by the admin dashboard.
     */
    public enum ApplicantFilter {
        /** Every application row. */
        ALL,
        /** Only rows waiting for admin reassignment. */
        WAITING_FOR_ADJUSTMENT
    }

    private final ModulePostingRepository moduleRepo = new ModulePostingRepository();
    private final RecruitmentApplicationRepository applicationRepo = new RecruitmentApplicationRepository();
    private final UserRepository userRepo = new UserRepository();
    private final TAProfileRepository profileRepo = new TAProfileRepository();
    private final ReassignLogRepository logRepo = new ReassignLogRepository();

    /**
     * Lightweight summary row representing a module posting shown on the
     * admin dashboard (module, MO display name, remaining vacancies, status).
     */
    public static final class CourseCardRow {
        private final ModulePosting module;
        private final String moDisplayName;
        private final int remaining;
        private final String recruitmentStatusText;

        public CourseCardRow(ModulePosting module, String moDisplayName, int remaining, String recruitmentStatusText) {
            this.module = module;
            this.moDisplayName = moDisplayName;
            this.remaining = remaining;
            this.recruitmentStatusText = recruitmentStatusText;
        }

        public ModulePosting getModule() {
            return module;
        }

        public String getMoDisplayName() {
            return moDisplayName;
        }

        public int getRemaining() {
            return remaining;
        }

        public String getRecruitmentStatusText() {
            return recruitmentStatusText;
        }
    }

    /**
     * Lightweight summary row representing an individual TA application used
     * by the admin applicant list. Contains identifying and display fields
     * (TA id, display name, module code/name, status, CV path, createdAt).
     */
    public static final class ApplicationCardRow {
        private final String applicationId;
        private final String taUserId;
        private final String taDisplayName;
        private final String moduleId;
        private final String moduleCode;
        private final String moduleName;
        private final ApplicationStatus status;
        private final boolean allowAdjustment;
        private final String cvFilePath;
        private final String createdAt;

        public ApplicationCardRow(
                String applicationId,
                String taUserId,
                String taDisplayName,
                String moduleId,
                String moduleCode,
                String moduleName,
                ApplicationStatus status,
                boolean allowAdjustment,
                String cvFilePath,
                String createdAt
        ) {
            this.applicationId = applicationId;
            this.taUserId = taUserId;
            this.taDisplayName = taDisplayName;
            this.moduleId = moduleId;
            this.moduleCode = moduleCode;
            this.moduleName = moduleName;
            this.status = status;
            this.allowAdjustment = allowAdjustment;
            this.cvFilePath = cvFilePath;
            this.createdAt = createdAt;
        }

        public String getApplicationId() {
            return applicationId;
        }

        public String getTaUserId() {
            return taUserId;
        }

        public String getTaDisplayName() {
            return taDisplayName;
        }

        public String getModuleId() {
            return moduleId;
        }

        public String getModuleCode() {
            return moduleCode;
        }

        public String getModuleName() {
            return moduleName;
        }

        public ApplicationStatus getStatus() {
            return status;
        }

        public boolean isAllowAdjustment() {
            return allowAdjustment;
        }

        public String getCvFilePath() {
            return cvFilePath;
        }

        public String getCreatedAt() {
            return createdAt;
        }
    }

    /**
     * Course recruitment cards for the admin overview, optionally filtered by finished state.
     *
     * @param filter ALL, FINISHED, or UNFINISHED
     * @return sorted course summary rows
     */
    public List<CourseCardRow> listCourseRecruitment(CourseFilter filter) {
        List<ModulePosting> modules = moduleRepo.findAll();
        Map<String, User> usersByQmId = toUserByQmId(userRepo.findAll());

        List<CourseCardRow> rows = new ArrayList<>();
        for (ModulePosting m : modules) {
            boolean finished = isModuleFinished(m);
            if (filter == CourseFilter.FINISHED && !finished) {
                continue;
            }
            if (filter == CourseFilter.UNFINISHED && finished) {
                continue;
            }

            String moDisplay = moDisplayName(m, usersByQmId);
            int remaining = Math.max(0, safeVacanciesTotal(m) - safeVacanciesFilled(m));
            String recruitmentStatusText = buildRecruitmentStatusText(remaining);
            rows.add(new CourseCardRow(m, moDisplay, remaining, recruitmentStatusText));
        }

        rows.sort(Comparator
                .comparing((CourseCardRow r) -> safeModuleCode(r.getModule()))
                .thenComparing((CourseCardRow r) -> {
                    ModulePosting m = r.getModule();
                    return m != null && m.getModuleName() != null ? m.getModuleName() : "";
                }));
        return rows;
    }

    /**
     * All TA applications for the reassignment dashboard, or only those waiting for admin assignment.
     *
     * @param filter ALL or WAITING_FOR_ADJUSTMENT
     * @return applicant rows sorted for admin review
     */
    public List<ApplicationCardRow> listApplicantDashboard(ApplicantFilter filter) {
        new TAService().reconcileAutoRejectWhenTaAcceptanceCapReached();
        List<RecruitmentApplication> applications = applicationRepo.findAll();
        Map<String, ModulePosting> moduleById = toModuleById(moduleRepo.findAll());
        Map<String, TAProfile> profileByQmId = toProfileByQmId(profileRepo.findAll());
        Map<String, User> userByQmId = toUserByQmId(userRepo.findAll());

        List<ApplicationCardRow> rows = new ArrayList<>();
        for (RecruitmentApplication app : applications) {
            ApplicationStatus status = app.getStatus() != null ? app.getStatus() : ApplicationStatus.SUBMITTED;
            boolean allowAdj = allowAdjustment(profileByQmId, app.getTaUserId());
            // Waiting applicants are those whose status is set to WAITING_FOR_ASSIGNMENT.
            // REJECTED is reserved for final rejected applications.
            boolean waiting = status == ApplicationStatus.WAITING_FOR_ASSIGNMENT && allowAdj;

            if (filter == ApplicantFilter.ALL) {
                // ALL: show all TA applications regardless of status.
            } else if (filter == ApplicantFilter.WAITING_FOR_ADJUSTMENT) {
                if (!waiting) {
                    continue;
                }
            }

            ModulePosting mod = moduleById.get(app.getModuleId());
            String moduleCode = mod != null && mod.getModuleCode() != null ? mod.getModuleCode() : app.getModuleId();
            String moduleName = mod != null && mod.getModuleName() != null ? mod.getModuleName() : "";

            String taDisplay = taDisplayName(app.getTaUserId(), profileByQmId, userByQmId);
            String cvPath = resolveCvPath(app, profileByQmId);

            rows.add(new ApplicationCardRow(
                    app.getApplicationId(),
                    app.getTaUserId(),
                    taDisplay,
                    app.getModuleId(),
                    moduleCode,
                    moduleName,
                    status,
                    allowAdj,
                    cvPath,
                    app.getCreatedAt()
            ));
        }

        rows.sort(Comparator.comparingInt(this::appStatusPriority));

        return rows;
    }

    /**
     * Open modules with remaining effective vacancy that can receive a reassigned TA.
     *
     * @return target modules sorted by code
     */
    public List<ModulePosting> listReassignableCourses() {
        List<ModulePosting> modules = moduleRepo.findAll();
        Map<String, Integer> placedByModule = countPlacedByModule(applicationRepo.findAll());
        List<ModulePosting> result = new ArrayList<>();
        for (ModulePosting m : modules) {
            int total = safeVacanciesTotal(m);
            int filled = effectiveVacanciesFilled(m, placedByModule);
            if (m.getStatus() == ModuleStatus.OPEN && total > 0 && filled < total) {
                result.add(m);
            }
        }
        result.sort(Comparator.comparing(ModulePosting::getModuleCode));
        return result;
    }

    /**
     * Moves a {@code WAITING_FOR_ASSIGNMENT} application to another open module,
     * updates vacancies, and appends a {@code REASSIGN} audit log entry.
     *
     * @param applicationId waiting application id
     * @param toModuleId destination open module
     * @param adminUserId admin performing the action
     * @return success or failure with message
     */
    public ActionResult reassignApplication(String applicationId, String toModuleId, String adminUserId) {
        if (applicationId == null || applicationId.isBlank() || toModuleId == null || toModuleId.isBlank()) {
            return ActionResult.failure("Invalid application or module id.");
        }
        if (adminUserId == null || adminUserId.isBlank()) {
            return ActionResult.failure("Invalid admin session.");
        }

        List<ModulePosting> modules = new ArrayList<>(moduleRepo.findAll());
        List<RecruitmentApplication> applications = new ArrayList<>(applicationRepo.findAll());
        List<ReassignLog> logs = new ArrayList<>(logRepo.findAll());

        RecruitmentApplication app = findApplicationById(applications, applicationId);
        if (app == null) {
            return ActionResult.failure("Application not found.");
        }

        Map<String, TAProfile> profileByQmId = toProfileByQmId(profileRepo.findAll());
        boolean allowAdj = allowAdjustment(profileByQmId, app.getTaUserId());
        if (!allowAdj) {
            return ActionResult.failure("This TA does not accept reassignment (allowAdjustment=false).");
        }

        ApplicationStatus curStatus = app.getStatus() != null ? app.getStatus() : ApplicationStatus.SUBMITTED;
        if (curStatus != ApplicationStatus.WAITING_FOR_ASSIGNMENT) {
            return ActionResult.failure("Application is not eligible for reassign (current: " + curStatus + ").");
        }

        ModulePosting fromModule = findModuleById(modules, app.getModuleId());
        ModulePosting toModule = findModuleById(modules, toModuleId);
        if (toModule == null) {
            return ActionResult.failure("Target module not found.");
        }
        if (toModuleId.equals(app.getModuleId())) {
            return ActionResult.failure("Target module must be different from the current module.");
        }

        // One application row per (TA, module): block reassign if another row already targets this module.
        // Skip the row being moved so M→M is not a false positive.
        for (RecruitmentApplication other : applications) {
            if (other == null) {
                continue;
            }
            if (applicationId.equals(other.getApplicationId())) {
                continue;
            }
            if (!app.getTaUserId().equals(other.getTaUserId())) {
                continue;
            }
            if (!toModuleId.equals(other.getModuleId())) {
                continue;
            }
            ApplicationStatus s = other.getStatus() != null ? other.getStatus() : ApplicationStatus.SUBMITTED;
            if (s == ApplicationStatus.REJECTED) {
                return ActionResult.failure("This TA was previously rejected for the target module and cannot be reassigned to it.");
            }
            return ActionResult.failure("This TA already has an application for the target module.");
        }

        Map<String, Integer> placedByModule = countPlacedByModule(applications);
        int total = safeVacanciesTotal(toModule);
        int filled = effectiveVacanciesFilled(toModule, placedByModule);
        if (total <= 0 || filled >= total) {
            return ActionResult.failure("Target module has no available vacancies.");
        }
        if (toModule.getStatus() != ModuleStatus.OPEN) {
            return ActionResult.failure("Target module is not open.");
        }

        String now = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        String fromModuleId = fromModule != null ? fromModule.getModuleId() : app.getModuleId();

        // Update application: move to new module and mark final admin reassignment.
        app.setModuleId(toModuleId);
        app.setStatus(ApplicationStatus.REASSIGNED);
        app.setMoDecisionBy(adminUserId);
        app.setDecisionTime(now);
        app.setUpdatedAt(now);

        // Update module capacity.
        toModule.setVacanciesFilled(filled + 1);
        toModule.setUpdatedAt(now);
        if (toModule.getVacanciesFilled() >= toModule.getVacanciesTotal()) {
            toModule.setStatus(ModuleStatus.FINISHED);
        }

        // Audit log.
        ReassignLog log = new ReassignLog();
        log.setLogId("log-" + UUID.randomUUID().toString().substring(0, 8));
        log.setApplicationId(app.getApplicationId());
        log.setFromModuleId(fromModuleId);
        log.setToModuleId(toModuleId);
        log.setActionType(ReassignActionType.REASSIGN);
        log.setAdminUserId(adminUserId);
        log.setReason("Admin reassign to " + toModuleId);
        log.setCreatedAt(now);
        logs.add(log);

        try {
            applicationRepo.saveAll(applications);
            moduleRepo.saveAll(modules);
            logRepo.saveAll(logs);
            new TAService().reconcileAutoRejectWhenTaAcceptanceCapReached();
            return ActionResult.success("Reassigned successfully.");
        } catch (IOException e) {
            return ActionResult.failure("Save failed: " + e.getMessage());
        }
    }

    /**
     * Permanently rejects a {@code WAITING_FOR_ASSIGNMENT} application (admin final reject).
     *
     * @param applicationId waiting application id
     * @param adminUserId admin performing the action
     * @return success or failure with message
     */
    public ActionResult finalRejectApplication(String applicationId, String adminUserId) {
        if (applicationId == null || applicationId.isBlank()) {
            return ActionResult.failure("Invalid application id.");
        }
        if (adminUserId == null || adminUserId.isBlank()) {
            return ActionResult.failure("Invalid admin session.");
        }

        List<RecruitmentApplication> applications = new ArrayList<>(applicationRepo.findAll());
        List<ReassignLog> logs = new ArrayList<>(logRepo.findAll());

        RecruitmentApplication app = findApplicationById(applications, applicationId);
        if (app == null) {
            return ActionResult.failure("Application not found.");
        }

        ApplicationStatus curStatus = app.getStatus() != null ? app.getStatus() : ApplicationStatus.SUBMITTED;
        if (curStatus != ApplicationStatus.WAITING_FOR_ASSIGNMENT) {
            return ActionResult.failure("Application is not eligible for final reject (current: " + curStatus + ").");
        }

        String now = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        app.setStatus(ApplicationStatus.REJECTED);
        app.setMoDecisionBy(adminUserId);
        app.setDecisionTime(now);
        app.setUpdatedAt(now);

        ReassignLog log = new ReassignLog();
        log.setLogId("log-" + UUID.randomUUID().toString().substring(0, 8));
        log.setApplicationId(app.getApplicationId());
        log.setFromModuleId(app.getModuleId());
        log.setToModuleId(null);
        log.setActionType(ReassignActionType.FINAL_REJECT);
        log.setAdminUserId(adminUserId);
        log.setReason("Final reject by admin");
        log.setCreatedAt(now);
        logs.add(log);

        try {
            applicationRepo.saveAll(applications);
            logRepo.saveAll(logs);
            return ActionResult.success("Application rejected successfully.");
        } catch (IOException e) {
            return ActionResult.failure("Save failed: " + e.getMessage());
        }
    }

    private int appStatusPriority(ApplicationCardRow row) {
        if (row == null) return Integer.MAX_VALUE;
        ApplicationStatus s = row.getStatus();
        if (s == ApplicationStatus.ACCEPTED) return 0;
        if (s == ApplicationStatus.WAITING_FOR_ASSIGNMENT) return 1;
        if (s == ApplicationStatus.REASSIGNED) return 2;
        if (s == ApplicationStatus.REJECTED) return 3;
        return 10;
    }

    private boolean isModuleFinished(ModulePosting m) {
        if (m == null) return true;
        if (m.getStatus() == ModuleStatus.FINISHED) return true;
        int total = safeVacanciesTotal(m);
        int filled = safeVacanciesFilled(m);
        return total > 0 && filled >= total;
    }

    private String buildRecruitmentStatusText(int remaining) {
        if (remaining <= 0) {
            return "Recruitment completed";
        }
        if (remaining == 1) {
            return "One spot remaining";
        }
        if (remaining == 2) {
            return "Two spots remaining";
        }
        return remaining + " spots remaining";
    }

    private int safeVacanciesTotal(ModulePosting m) {
        if (m == null) return 0;
        return Math.max(0, m.getVacanciesTotal());
    }

    private int safeVacanciesFilled(ModulePosting m) {
        if (m == null) return 0;
        return Math.max(0, m.getVacanciesFilled());
    }

    private int effectiveVacanciesFilled(ModulePosting m, Map<String, Integer> placedByModule) {
        if (m == null) return 0;
        int stored = safeVacanciesFilled(m);
        int live = placedByModule == null ? 0 : placedByModule.getOrDefault(m.getModuleId(), 0);
        return Math.max(stored, live);
    }

    private Map<String, Integer> countPlacedByModule(List<RecruitmentApplication> applications) {
        Map<String, Integer> map = new HashMap<>();
        if (applications == null) return map;
        for (RecruitmentApplication app : applications) {
            if (app == null || app.getModuleId() == null || app.getModuleId().isBlank()) {
                continue;
            }
            ApplicationStatus status = app.getStatus() != null ? app.getStatus() : ApplicationStatus.SUBMITTED;
            if (countsAsModulePlacement(status)) {
                map.merge(app.getModuleId(), 1, Integer::sum);
            }
        }
        return map;
    }

    private boolean countsAsModulePlacement(ApplicationStatus status) {
        return status == ApplicationStatus.ACCEPTED || status == ApplicationStatus.REASSIGNED;
    }

    private String safeModuleCode(ModulePosting m) {
        if (m == null || m.getModuleCode() == null) return "";
        return m.getModuleCode();
    }

    private Map<String, TAProfile> toProfileByQmId(List<TAProfile> profiles) {
        Map<String, TAProfile> map = new HashMap<>();
        if (profiles == null) return map;
        for (TAProfile p : profiles) {
            if (p != null && p.getQmId() != null) {
                map.put(p.getQmId(), p);
            }
        }
        return map;
    }

    private Map<String, ModulePosting> toModuleById(List<ModulePosting> modules) {
        Map<String, ModulePosting> map = new HashMap<>();
        if (modules == null) return map;
        for (ModulePosting m : modules) {
            if (m != null && m.getModuleId() != null) {
                map.put(m.getModuleId(), m);
            }
        }
        return map;
    }

    private Map<String, User> toUserByQmId(List<User> users) {
        Map<String, User> map = new HashMap<>();
        if (users == null) return map;
        for (User u : users) {
            if (u != null && u.getQmId() != null) {
                map.put(u.getQmId(), u);
            }
        }
        return map;
    }

    private String moDisplayName(ModulePosting m, Map<String, User> usersByQmId) {
        if (m == null) return "-";
        String moId = m.getMoUserId();
        User u = usersByQmId.get(moId);
        if (u == null) {
            return moId != null ? moId : "-";
        }
        if (u.getName() != null && !u.getName().isBlank()) {
            return u.getName();
        }
        return u.getQmId();
    }

    private String taDisplayName(String taUserId, Map<String, TAProfile> profileByQmId, Map<String, User> userByQmId) {
        TAProfile p = profileByQmId.get(taUserId);
        if (p != null && p.getName() != null && !p.getName().isBlank()) {
            return p.getName();
        }
        User u = userByQmId.get(taUserId);
        if (u != null && u.getName() != null && !u.getName().isBlank()) {
            return u.getName();
        }
        return taUserId;
    }

    private boolean allowAdjustment(Map<String, TAProfile> profileByQmId, String taUserId) {
        TAProfile p = profileByQmId.get(taUserId);
        return p == null || p.isAllowAdjustment();
    }

    private String resolveCvPath(RecruitmentApplication app, Map<String, TAProfile> profileByQmId) {
        if (app != null && app.getCvFilePath() != null && !app.getCvFilePath().isBlank()) {
            return app.getCvFilePath();
        }
        TAProfile p = profileByQmId.get(app.getTaUserId());
        return p != null ? p.getCvFilePath() : null;
    }

    private RecruitmentApplication findApplicationById(List<RecruitmentApplication> applications, String applicationId) {
        if (applications == null) return null;
        for (RecruitmentApplication a : applications) {
            if (a != null && applicationId.equals(a.getApplicationId())) {
                return a;
            }
        }
        return null;
    }

    private ModulePosting findModuleById(List<ModulePosting> modules, String moduleId) {
        if (modules == null) return null;
        for (ModulePosting m : modules) {
            if (m != null && moduleId.equals(m.getModuleId())) {
                return m;
            }
        }
        return null;
    }

    /**
     * Whether any application is still awaiting MO review.
     *
     * @return {@code true} when at least one row is {@link ApplicationStatus#SUBMITTED}
     */
    public boolean hasUnreviewedApplications() {
        List<RecruitmentApplication> apps = applicationRepo.findAll();
        return apps.stream().anyMatch(app -> app.getStatus() == ApplicationStatus.SUBMITTED);
    }

    /**
     * Counts rows in {@code reassign_logs.json} by action type (for analytics dashboards).
     *
     * @return counts per {@link ReassignActionType} (zeros for missing types)
     */
    public Map<ReassignActionType, Long> countReassignLogsByActionType() {
        Map<ReassignActionType, Long> map = new EnumMap<>(ReassignActionType.class);
        for (ReassignActionType t : ReassignActionType.values()) {
            map.put(t, 0L);
        }
        for (ReassignLog log : logRepo.findAll()) {
            if (log == null || log.getActionType() == null) {
                continue;
            }
            map.merge(log.getActionType(), 1L, Long::sum);
        }
        return map;
    }

    /**
     * Aggregated admin reassignments for the adjustment flow diagram (from → to, count).
     *
     * This inspects the reassign log and produces a list of directed edges
     * with counts suitable for rendering a flow/heatmap showing common moves.
     *
     * @return list of adjustment flow edges (fromModuleId → toModuleId with count)
     */
    public List<AdjustmentFlowEdge> listAdjustmentFlowEdges() {
        Map<String, ModulePosting> modById = toModuleById(moduleRepo.findAll());
        Map<String, Map<String, Integer>> fromTo = new HashMap<>();
        for (ReassignLog log : logRepo.findAll()) {
            if (log == null || log.getActionType() != ReassignActionType.REASSIGN) {
                continue;
            }
            String fromId = log.getFromModuleId();
            String toId = log.getToModuleId();
            if (fromId == null || toId == null || fromId.isBlank() || toId.isBlank()) {
                continue;
            }
            fromTo.computeIfAbsent(fromId, k -> new HashMap<>()).merge(toId, 1, Integer::sum);
        }
        List<AdjustmentFlowEdge> out = new ArrayList<>();
        for (Map.Entry<String, Map<String, Integer>> e : fromTo.entrySet()) {
            String fromId = e.getKey();
            for (Map.Entry<String, Integer> e2 : e.getValue().entrySet()) {
                String toId = e2.getKey();
                int cnt = e2.getValue();
                out.add(new AdjustmentFlowEdge(
                        fromId,
                        toId,
                        moduleShortLabel(modById.get(fromId), fromId),
                        moduleShortLabel(modById.get(toId), toId),
                        cnt));
            }
        }
        out.sort(Comparator
                .comparing(AdjustmentFlowEdge::getFromLabel, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(AdjustmentFlowEdge::getToLabel, String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    private static String moduleShortLabel(ModulePosting m, String fallbackId) {
        if (m == null) {
            return fallbackId != null ? fallbackId : "";
        }
        String code = m.getModuleCode() != null ? m.getModuleCode() : "";
        String name = m.getModuleName() != null ? m.getModuleName() : "";
        if (!code.isEmpty() && !name.isEmpty()) {
            return code + " - " + name;
        }
        if (!code.isEmpty()) {
            return code;
        }
        if (!name.isEmpty()) {
            return name;
        }
        return m.getModuleId() != null ? m.getModuleId() : "";
    }

    /**
     * Model describing a directed edge in the reassignment flow graph.
     *
     * Contains source and destination module ids and human-readable labels
     * along with the observed count of reassignments between them.
     */
    public static final class AdjustmentFlowEdge {
        private final String fromModuleId;
        private final String toModuleId;
        private final String fromLabel;
        private final String toLabel;
        private final int count;

        public AdjustmentFlowEdge(
                String fromModuleId,
                String toModuleId,
                String fromLabel,
                String toLabel,
                int count) {
            this.fromModuleId = fromModuleId;
            this.toModuleId = toModuleId;
            this.fromLabel = fromLabel;
            this.toLabel = toLabel;
            this.count = count;
        }

        public String getFromModuleId() {
            return fromModuleId;
        }

        public String getToModuleId() {
            return toModuleId;
        }

        public String getFromLabel() {
            return fromLabel;
        }

        public String getToLabel() {
            return toLabel;
        }

        public int getCount() {
            return count;
        }
    }

    /**
     * One summary line per MO who still has {@link ApplicationStatus#SUBMITTED} applications
     * on modules they own (blocks reassignment until MO review completes).
     *
     * @return human-readable lines for the admin UI
     */
    public List<String> listMoPendingSubmittedSummaryLines() {
        List<ModulePosting> modules = moduleRepo.findAll();
        Map<String, ModulePosting> modById = new HashMap<>();
        for (ModulePosting m : modules) {
            if (m != null && m.getModuleId() != null) {
                modById.put(m.getModuleId(), m);
            }
        }
        Map<String, User> userByQmId = new HashMap<>();
        for (User u : userRepo.findAll()) {
            if (u != null && u.getQmId() != null) {
                userByQmId.put(u.getQmId(), u);
            }
        }
        Map<String, Map<String, Integer>> byMo = new HashMap<>();
        for (RecruitmentApplication app : applicationRepo.findAll()) {
            if (app == null || app.getStatus() != ApplicationStatus.SUBMITTED) {
                continue;
            }
            String mid = app.getModuleId();
            ModulePosting m = mid == null ? null : modById.get(mid);
            if (m == null) {
                continue;
            }
            String moId = m.getMoUserId();
            if (moId == null || moId.isBlank()) {
                continue;
            }
            byMo.computeIfAbsent(moId, k -> new HashMap<>()).merge(mid, 1, Integer::sum);
        }
        List<String> moIds = new ArrayList<>(byMo.keySet());
        moIds.sort(Comparator.comparing(id -> moDisplayNameForAdmin(id, userByQmId), String.CASE_INSENSITIVE_ORDER));
        List<String> lines = new ArrayList<>();
        for (String moId : moIds) {
            Map<String, Integer> perMod = byMo.get(moId);
            List<String> modIds = new ArrayList<>(perMod.keySet());
            modIds.sort(Comparator.comparing(
                    mid -> {
                        ModulePosting mm = modById.get(mid);
                        return mm != null && mm.getModuleCode() != null ? mm.getModuleCode() : mid;
                    },
                    String.CASE_INSENSITIVE_ORDER));
            StringBuilder sb = new StringBuilder();
            for (String modId : modIds) {
                int cnt = perMod.get(modId);
                ModulePosting mm = modById.get(modId);
                String code = mm != null && mm.getModuleCode() != null ? mm.getModuleCode() : modId;
                if (sb.length() > 0) {
                    sb.append("; ");
                }
                sb.append(code).append(" (").append(cnt).append(")");
            }
            lines.add(moDisplayNameForAdmin(moId, userByQmId) + " (" + moId + "): " + sb);
        }
        return lines;
    }

    private static String moDisplayNameForAdmin(String moUserId, Map<String, User> userByQmId) {
        User u = userByQmId.get(moUserId);
        if (u == null) {
            return moUserId;
        }
        String n = u.getName();
        return (n == null || n.isBlank()) ? moUserId : n.trim();
    }

    /**
     * All module postings for Admin AI insight picker (sorted by code).
     *
     * @return all modules
     */
    public List<ModulePosting> listAllModulesForInsight() {
        List<ModulePosting> modules = new ArrayList<>(moduleRepo.findAll());
        modules.sort(Comparator.comparing(m -> safeModuleCode(m), String.CASE_INSENSITIVE_ORDER));
        return modules;
    }

    /**
     * All TA profiles for Admin AI insight picker (sorted by display name).
     *
     * @return all profiles
     */
    public List<TAProfile> listAllTaProfilesForInsight() {
        List<TAProfile> profiles = new ArrayList<>(profileRepo.findAll());
        Map<String, TAProfile> byQm = toProfileByQmId(profiles);
        Map<String, User> byUser = toUserByQmId(userRepo.findAll());
        profiles.sort(Comparator.comparing(
                (TAProfile p) -> taDisplayName(p.getQmId(), byQm, byUser),
                String.CASE_INSENSITIVE_ORDER));
        return profiles;
    }

    /**
     * Simple result wrapper for admin actions (success/failure with message).
     */
    public static final class ActionResult {
        private final boolean success;
        private final String message;

        private ActionResult(boolean success, String message) {
            this.success = success;
            this.message = message;
        }

        public static ActionResult success(String message) {
            return new ActionResult(true, message);
        }

        public static ActionResult failure(String message) {
            return new ActionResult(false, message);
        }

        public boolean isSuccess() {
            return success;
        }

        public String getMessage() {
            return message;
        }
    }
}

