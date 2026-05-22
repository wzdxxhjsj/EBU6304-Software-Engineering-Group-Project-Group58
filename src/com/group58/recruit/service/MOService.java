package com.group58.recruit.service;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.group58.recruit.model.ApplicationStatus;
import com.group58.recruit.model.ModulePosting;
import com.group58.recruit.model.ModuleStatus;
import com.group58.recruit.model.RecruitmentApplication;
import com.group58.recruit.model.TAProfile;
import com.group58.recruit.model.User;
import com.group58.recruit.repository.ModulePostingRepository;
import com.group58.recruit.repository.RecruitmentApplicationRepository;
import com.group58.recruit.repository.TAProfileRepository;
import com.group58.recruit.repository.UserRepository;

/**
 * Provides MO-side recruitment workflows such as module management,
 * applicant review, and acceptance/rejection decisions.
 */
public final class MOService {

    private final ModulePostingRepository moduleRepo = new ModulePostingRepository();
    private final RecruitmentApplicationRepository applicationRepo = new RecruitmentApplicationRepository();
    private final TAProfileRepository profileRepo = new TAProfileRepository();
    private final UserRepository userRepo = new UserRepository();

    // ─────────────────────── Module queries ───────────────────────

    /**
     * Returns all modules owned by the given MO, prioritising open modules and then sorting by module code.
     *
     * @param moUserId MO account id
     * @return owned modules (open first, then by code)
     */
    public List<ModulePosting> getMyModules(String moUserId) {
        List<ModulePosting> result = new ArrayList<>();
        for (ModulePosting m : moduleRepo.findAll()) {
            if (moUserId.equals(m.getMoUserId())) {
                result.add(m);
            }
        }
        result.sort((a, b) -> {
            // OPEN before CLOSED
            int statusCmp = (b.getStatus() == ModuleStatus.OPEN ? 1 : 0) - (a.getStatus() == ModuleStatus.OPEN ? 1 : 0);
            if (statusCmp != 0)
                return statusCmp;
            return a.getModuleCode().compareToIgnoreCase(b.getModuleCode());
        });
        return result;
    }

    /**
     * Finds a module by its id, returning {@code null} when no match exists.
     *
     * @param moduleId stable module id
     * @return posting or {@code null}
     */
    public ModulePosting findModuleById(String moduleId) {
        for (ModulePosting m : moduleRepo.findAll()) {
            if (moduleId.equals(m.getModuleId()))
                return m;
        }
        return null;
    }

    // ─────────────────────── Applicant queries ────────────────────

    /**
     * Returns all applications for one module, enriched with TA profile and user display data.
     * Submitted applications are shown first, then newer applications before older ones.
     *
     * @param moduleId module to list
     * @return applicant rows for the MO review table
     */
    public List<ApplicantRow> getApplicantsForModule(String moduleId) {
        new TAService().reconcileAutoRejectWhenTaAcceptanceCapReached();
        Map<String, TAProfile> profileByQmId = new HashMap<>();
        for (TAProfile p : profileRepo.findAll()) {
            profileByQmId.put(p.getQmId(), p);
        }
        Map<String, User> userByQmId = new HashMap<>();
        for (User u : userRepo.findAll()) {
            userByQmId.put(u.getQmId(), u);
        }

        List<ApplicantRow> rows = new ArrayList<>();
        for (RecruitmentApplication app : applicationRepo.findAll()) {
            if (!moduleId.equals(app.getModuleId()))
                continue;
            String taId = app.getTaUserId();
            TAProfile profile = profileByQmId.get(taId);
            User user = userByQmId.get(taId);

            String taName = profile != null && profile.getName() != null && !profile.getName().isBlank()
                    ? profile.getName()
                    : (user != null ? user.getName() : taId);
            String taEmail = profile != null && profile.getEmail() != null ? profile.getEmail()
                    : (user != null ? user.getEmail() : "");
            String taPhone = profile != null && profile.getPhone() != null ? profile.getPhone() : "";
            List<String> skills = profile != null && profile.getSkills() != null ? profile.getSkills()
                    : new ArrayList<>();
            boolean allowAdj = profile == null || profile.isAllowAdjustment();
            String cvPath = app.getCvFilePath() != null ? app.getCvFilePath()
                    : (profile != null ? profile.getCvFilePath() : null);
            ApplicationStatus status = app.getStatus() != null ? app.getStatus() : ApplicationStatus.SUBMITTED;

            rows.add(new ApplicantRow(
                    app.getApplicationId(), taId, taName, taEmail, taPhone,
                    skills, allowAdj, cvPath,
                    status, app.getCreatedAt()));
        }

        rows.sort((a, b) -> {
            // SUBMITTED first
            boolean aSubmit = a.getStatus() == ApplicationStatus.SUBMITTED;
            boolean bSubmit = b.getStatus() == ApplicationStatus.SUBMITTED;
            if (aSubmit != bSubmit)
                return aSubmit ? -1 : 1;
            // then newest first
            String ca = a.getCreatedAt() != null ? a.getCreatedAt() : "";
            String cb = b.getCreatedAt() != null ? b.getCreatedAt() : "";
            return cb.compareTo(ca);
        });
        return rows;
    }

    // ─────────────────────── Accept / Reject ──────────────────────

    /**
     * Accepts a submitted application and updates the module vacancy state accordingly.
     *
     * @param applicationId application row id
     * @param moUserId MO performing the decision
     * @return success or failure with message
     */
    public MOActionResult acceptApplication(String applicationId, String moUserId) {
        List<RecruitmentApplication> all = new ArrayList<>(applicationRepo.findAll());
        RecruitmentApplication target = findApp(all, applicationId);
        if (target == null)
            return MOActionResult.failure("Application not found.");
        if (target.getStatus() != ApplicationStatus.SUBMITTED)
            return MOActionResult
                    .failure("Application is not in SUBMITTED state (current: " + target.getStatus() + ").");

        // check module capacity
        ModulePosting module = findModuleById(target.getModuleId());
        if (module == null)
            return MOActionResult.failure("Module not found.");
        if (module.getStatus() != ModuleStatus.OPEN)
            return MOActionResult.failure("Module is not open.");

        long alreadyAccepted = countAccepted(all, target.getModuleId());
        if (alreadyAccepted >= module.getVacanciesTotal())
            return MOActionResult.failure(
                    "Module is already full (" + module.getVacanciesTotal() + "/" + module.getVacanciesTotal() + ").");

        // update application
        String now = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        target.setStatus(ApplicationStatus.ACCEPTED);
        target.setMoDecisionBy(moUserId);
        target.setDecisionTime(now);
        target.setUpdatedAt(now);

        // update module vacanciesFilled
        module.setVacanciesFilled(module.getVacanciesFilled() + 1);
        module.setUpdatedAt(now);
        // if full, mark recruitment finished (distinct from manual early close)
        if (module.getVacanciesFilled() >= module.getVacanciesTotal()) {
            module.setStatus(ModuleStatus.FINISHED);
        }

        try {
            applicationRepo.saveAll(all);
            saveModule(module);
            new TAService().reconcileAutoRejectWhenTaAcceptanceCapReached();
            return MOActionResult.success("Application accepted.");
        } catch (IOException e) {
            return MOActionResult.failure("Save failed: " + e.getMessage());
        }
    }

    /**
     * Rejects a submitted application and routes it to the correct post-rejection state.
     *
     * @param applicationId application row id
     * @param moUserId MO performing the decision
     * @return success or failure with message
     */
    public MOActionResult rejectApplication(String applicationId, String moUserId) {
        List<RecruitmentApplication> all = new ArrayList<>(applicationRepo.findAll());
        RecruitmentApplication target = findApp(all, applicationId);
        if (target == null)
            return MOActionResult.failure("Application not found.");
        if (target.getStatus() != ApplicationStatus.SUBMITTED)
            return MOActionResult
                    .failure("Application is not in SUBMITTED state (current: " + target.getStatus() + ").");

        String now = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        // If the TA accepts adjustment (profile-level flag), convert MO reject ->
        // waiting for admin assignment.
        // Otherwise keep it as a final REJECTED state.
        boolean allowAdj = true;
        String taUserId = target.getTaUserId();
        for (TAProfile p : profileRepo.findAll()) {
            if (p != null && taUserId != null && taUserId.equals(p.getQmId())) {
                allowAdj = p.isAllowAdjustment();
                break;
            }
        }
        target.setStatus(allowAdj ? ApplicationStatus.WAITING_FOR_ASSIGNMENT : ApplicationStatus.REJECTED);
        target.setMoDecisionBy(moUserId);
        target.setDecisionTime(now);
        target.setUpdatedAt(now);

        try {
            applicationRepo.saveAll(all);
            return MOActionResult.success(
                    allowAdj ? "Application rejected by MO, waiting for admin adjustment." : "Application rejected.");
        } catch (IOException e) {
            return MOActionResult.failure("Save failed: " + e.getMessage());
        }
    }

    // ─────────────────────── Summary ──────────────────────────────

    /**
     * Counts accepted applications for a module from the supplied live application list.
     */
    private long countAccepted(List<RecruitmentApplication> all, String moduleId) {
        return all.stream()
                .filter(a -> moduleId.equals(a.getModuleId())
                        && (a.getStatus() == ApplicationStatus.ACCEPTED
                        || a.getStatus() == ApplicationStatus.REASSIGNED))
                .count();
    }

    /**
     * Counts submitted applications currently pending review for a module.
     *
     * @param moduleId module to inspect
     * @return count of {@link ApplicationStatus#SUBMITTED} rows
     */
    public int countPendingForModule(String moduleId) {
        int count = 0;
        for (RecruitmentApplication a : applicationRepo.findAll()) {
            if (moduleId.equals(a.getModuleId()) && a.getStatus() == ApplicationStatus.SUBMITTED)
                count++;
        }
        return count;
    }

    // ─────────────────────── Helpers ──────────────────────────────

    private RecruitmentApplication findApp(List<RecruitmentApplication> all, String appId) {
        for (RecruitmentApplication a : all) {
            if (appId.equals(a.getApplicationId()))
                return a;
        }
        return null;
    }

    private void saveModule(ModulePosting updated) throws IOException {
        List<ModulePosting> all = new ArrayList<>(moduleRepo.findAll());
        for (int i = 0; i < all.size(); i++) {
            if (updated.getModuleId().equals(all.get(i).getModuleId())) {
                all.set(i, updated);
                break;
            }
        }
        moduleRepo.saveAll(all);
    }

    // ─────────────────────── Result types ─────────────────────────

    /** Success or failure from an MO write operation. */
    public static final class MOActionResult {
        private final boolean success;
        private final String message;

        private MOActionResult(boolean success, String message) {
            this.success = success;
            this.message = message;
        }

        public static MOActionResult success(String msg) {
            return new MOActionResult(true, msg);
        }

        public static MOActionResult failure(String msg) {
            return new MOActionResult(false, msg);
        }

        public boolean isSuccess() {
            return success;
        }

        public String getMessage() {
            return message;
        }
    }

    /** Applicant summary for one module (profile + application fields). */
    public static final class ApplicantRow {
        private final String applicationId;
        private final String taUserId;
        private final String taName;
        private final String taEmail;
        private final String taPhone;
        private final List<String> skills;
        private final boolean allowAdjustment;
        private final String cvFilePath;
        private final ApplicationStatus status;
        private final String createdAt;

        public ApplicantRow(String applicationId, String taUserId, String taName,
                String taEmail, String taPhone, List<String> skills,
                boolean allowAdjustment, String cvFilePath,
                ApplicationStatus status, String createdAt) {
            this.applicationId = applicationId;
            this.taUserId = taUserId;
            this.taName = taName;
            this.taEmail = taEmail;
            this.taPhone = taPhone;
            this.skills = skills;
            this.allowAdjustment = allowAdjustment;
            this.cvFilePath = cvFilePath;
            this.status = status;
            this.createdAt = createdAt;
        }

        public String getApplicationId() {
            return applicationId;
        }

        public String getTaUserId() {
            return taUserId;
        }

        public String getTaName() {
            return taName;
        }

        public String getTaEmail() {
            return taEmail;
        }

        public String getTaPhone() {
            return taPhone;
        }

        public List<String> getSkills() {
            return skills;
        }

        public boolean isAllowAdjustment() {
            return allowAdjustment;
        }

        public String getCvFilePath() {
            return cvFilePath;
        }

        public ApplicationStatus getStatus() {
            return status;
        }

        public String getCreatedAt() {
            return createdAt;
        }
    }

    // ─────────────────────── Module CRUD operations ──────────────────────

    /**
     * Creates a new module posting for the specified MO after validating required fields.
     *
     * @param newModule fields to persist (id assigned when blank)
     * @param moUserId owning MO
     * @return success or failure with message
     */
    public MOActionResult createModule(ModulePosting newModule, String moUserId) {
        // Validate required fields
        if (newModule.getModuleCode() == null || newModule.getModuleCode().isBlank()) {
            return MOActionResult.failure("Module code is required.");
        }
        if (newModule.getModuleName() == null || newModule.getModuleName().isBlank()) {
            return MOActionResult.failure("Module name is required.");
        }
        if (newModule.getVacanciesTotal() <= 0) {
            return MOActionResult.failure("Vacancies must be positive.");
        }

        // Generate unique moduleId
        String baseId = "mod-" + newModule.getModuleCode().toLowerCase().replaceAll("[^a-z0-9]", "") + "-2026s";
        String moduleId = baseId;
        int counter = 1;
        while (findModuleById(moduleId) != null) {
            moduleId = baseId + "-" + (counter++);
        }
        newModule.setModuleId(moduleId);
        newModule.setMoUserId(moUserId);
        newModule.setVacanciesFilled(0);
        newModule.setStatus(ModuleStatus.OPEN);
        String now = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        newModule.setCreatedAt(now);
        newModule.setUpdatedAt(now);

        List<ModulePosting> all = new ArrayList<>(moduleRepo.findAll());
        all.add(newModule);
        try {
            moduleRepo.saveAll(all);
            return MOActionResult.success("Module created successfully.");
        } catch (IOException e) {
            return MOActionResult.failure("Save failed: " + e.getMessage());
        }
    }

    /**
     * Updates an existing module posting while preserving immutable ownership fields.
     *
     * @param updatedModule edited posting (must include existing {@code moduleId})
     * @param moUserId owning MO (must match posting owner)
     * @return success or failure with message
     */
    public MOActionResult updateModule(ModulePosting updatedModule, String moUserId) {
        ModulePosting existing = findModuleById(updatedModule.getModuleId());
        if (existing == null) {
            return MOActionResult.failure("Module not found.");
        }
        if (!moUserId.equals(existing.getMoUserId())) {
            return MOActionResult.failure("You are not authorized to edit this module.");
        }
        if (updatedModule.getModuleCode() == null || updatedModule.getModuleCode().isBlank()) {
            return MOActionResult.failure("Module code is required.");
        }

        // Preserve immutable fields (moduleId stays stable for linked applications)
        updatedModule.setModuleId(existing.getModuleId());
        updatedModule.setModuleCode(updatedModule.getModuleCode().trim());
        updatedModule.setMoUserId(existing.getMoUserId());
        updatedModule.setCreatedAt(existing.getCreatedAt());
        updatedModule.setUpdatedAt(LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));

        // Ensure vacanciesFilled does not exceed total
        if (updatedModule.getVacanciesFilled() > updatedModule.getVacanciesTotal()) {
            updatedModule.setVacanciesFilled(updatedModule.getVacanciesTotal());
        }

        applyFinishedWhenFull(updatedModule);

        // If status is changed to CLOSED, ensure no new applications can be made
        // (handled by TA side)
        List<ModulePosting> all = new ArrayList<>(moduleRepo.findAll());
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).getModuleId().equals(updatedModule.getModuleId())) {
                all.set(i, updatedModule);
                break;
            }
        }
        try {
            moduleRepo.saveAll(all);
            return MOActionResult.success("Module updated successfully.");
        } catch (IOException e) {
            return MOActionResult.failure("Save failed: " + e.getMessage());
        }
    }

    /**
     * Marks a module as finished when its filled vacancies reach capacity and it is still open.
     */
    private static void applyFinishedWhenFull(ModulePosting m) {
        if (m == null) {
            return;
        }
        int total = m.getVacanciesTotal();
        if (total > 0 && m.getVacanciesFilled() >= total && m.getStatus() == ModuleStatus.OPEN) {
            m.setStatus(ModuleStatus.FINISHED);
        }
    }

    /**
     * Reconciles persisted modules so any open module that is already full becomes finished.
     * Safe to call on startup; persists when any posting changes.
     */
    public void reconcileOpenModulesThatAreFullOnDisk() {
        List<ModulePosting> all = new ArrayList<>(moduleRepo.findAll());
        String now = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        boolean changed = false;
        for (ModulePosting m : all) {
            if (m.getVacanciesTotal() > 0 && m.getVacanciesFilled() >= m.getVacanciesTotal()
                    && m.getStatus() == ModuleStatus.OPEN) {
                m.setStatus(ModuleStatus.FINISHED);
                m.setUpdatedAt(now);
                changed = true;
            }
        }
        if (changed) {
            try {
                moduleRepo.saveAll(all);
            } catch (IOException ignored) {
                // Startup should still continue if fix cannot be persisted.
            }
        }
    }

    /**
     * Closes a module after verifying the caller owns it.
     *
     * @param moduleId module to close
     * @param moUserId owning MO
     * @return success or failure with message
     */
    public MOActionResult closeModule(String moduleId, String moUserId) {
        ModulePosting module = findModuleById(moduleId);
        if (module == null) {
            return MOActionResult.failure("Module not found.");
        }
        if (!moUserId.equals(module.getMoUserId())) {
            return MOActionResult.failure("You are not authorized to close this module.");
        }
        if (module.getStatus() == ModuleStatus.CLOSED) {
            return MOActionResult.failure("Module is already closed.");
        }
        module.setStatus(ModuleStatus.CLOSED);
        module.setUpdatedAt(LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        List<ModulePosting> all = new ArrayList<>(moduleRepo.findAll());
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).getModuleId().equals(moduleId)) {
                all.set(i, module);
                break;
            }
        }
        try {
            moduleRepo.saveAll(all);
            return MOActionResult.success("Module closed successfully.");
        } catch (IOException e) {
            return MOActionResult.failure("Save failed: " + e.getMessage());
        }
    }

}
