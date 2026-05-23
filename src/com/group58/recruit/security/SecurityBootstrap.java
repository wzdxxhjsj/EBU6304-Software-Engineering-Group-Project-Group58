package com.group58.recruit.security;

import java.io.IOException;
import java.util.List;

import com.group58.recruit.model.RecruitmentApplication;
import com.group58.recruit.model.TAProfile;
import com.group58.recruit.model.User;
import com.group58.recruit.repository.RecruitmentApplicationRepository;
import com.group58.recruit.repository.TAProfileRepository;
import com.group58.recruit.repository.UserRepository;

/**
 * One-time migration: hash plaintext passwords and encrypt sensitive JSON fields at rest.
 */
public final class SecurityBootstrap {

    private SecurityBootstrap() {
    }

    public static void initialize() {
        AppSecrets.ensureDataEncryptionKey();
        migratePasswords();
        persistEncryptedFieldsIfNeeded();
    }

    private static void migratePasswords() {
        UserRepository repo = new UserRepository();
        List<User> users = repo.findAll();
        boolean changed = false;
        for (User user : users) {
            String stored = user.getPassword();
            if (stored == null || stored.isBlank() || PasswordHasher.isEncoded(stored)) {
                continue;
            }
            user.setPassword(PasswordHasher.hash(stored));
            changed = true;
        }
        if (changed) {
            try {
                repo.saveAll(users);
            } catch (IOException ignored) {
                // App still starts; login may accept legacy plaintext until next successful save.
            }
        }
    }

    private static void persistEncryptedFieldsIfNeeded() {
        persistUsersIfNeeded();
        persistProfilesIfNeeded();
        persistApplicationsIfNeeded();
    }

    private static void persistUsersIfNeeded() {
        UserRepository repo = new UserRepository();
        List<User> users = repo.findAll();
        boolean needs = users.stream().anyMatch(u -> u.getEmail() != null && !u.getEmail().isBlank()
                && !FieldEncryption.isEncrypted(u.getEmail()));
        if (needs) {
            try {
                repo.saveAll(users);
            } catch (IOException ignored) {
            }
        }
    }

    private static void persistProfilesIfNeeded() {
        TAProfileRepository repo = new TAProfileRepository();
        List<TAProfile> profiles = repo.findAll();
        boolean needs = profiles.stream().anyMatch(SecurityBootstrap::profileHasPlainSensitiveFields);
        if (needs) {
            try {
                repo.saveAll(profiles);
            } catch (IOException ignored) {
            }
        }
    }

    private static void persistApplicationsIfNeeded() {
        RecruitmentApplicationRepository repo = new RecruitmentApplicationRepository();
        List<RecruitmentApplication> apps = repo.findAll();
        boolean needs = apps.stream().anyMatch(SecurityBootstrap::applicationHasPlainSensitiveFields);
        if (needs) {
            try {
                repo.saveAll(apps);
            } catch (IOException ignored) {
            }
        }
    }

    private static boolean profileHasPlainSensitiveFields(TAProfile profile) {
        return (profile.getPhone() != null && !profile.getPhone().isBlank()
                && !FieldEncryption.isEncrypted(profile.getPhone()))
                || (profile.getEmail() != null && !profile.getEmail().isBlank()
                && !FieldEncryption.isEncrypted(profile.getEmail()));
    }

    private static boolean applicationHasPlainSensitiveFields(RecruitmentApplication app) {
        return (app.getCvFilePath() != null && !app.getCvFilePath().isBlank()
                && !FieldEncryption.isEncrypted(app.getCvFilePath()))
                || (app.getCvSnapshotPath() != null && !app.getCvSnapshotPath().isBlank()
                && !FieldEncryption.isEncrypted(app.getCvSnapshotPath()));
    }
}
