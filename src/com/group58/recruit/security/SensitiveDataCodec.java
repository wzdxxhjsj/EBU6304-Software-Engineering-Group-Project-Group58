package com.group58.recruit.security;

import javax.crypto.SecretKey;

import com.group58.recruit.model.RecruitmentApplication;
import com.group58.recruit.model.TAProfile;
import com.group58.recruit.model.User;

/**
 * Encrypts / decrypts selected string fields before JSON persistence.
 */
public final class SensitiveDataCodec {

    private SensitiveDataCodec() {
    }

    public static void decryptUser(User user, SecretKey key) {
        if (user == null) {
            return;
        }
        user.setEmail(FieldEncryption.decrypt(user.getEmail(), key));
    }

    public static void encryptUser(User user, SecretKey key) {
        if (user == null) {
            return;
        }
        String email = user.getEmail();
        if (email != null && !email.isBlank()) {
            user.setEmail(FieldEncryption.encrypt(email, key));
        }
    }

    public static void decryptProfile(TAProfile profile, SecretKey key) {
        if (profile == null) {
            return;
        }
        profile.setPhone(FieldEncryption.decrypt(profile.getPhone(), key));
        profile.setEmail(FieldEncryption.decrypt(profile.getEmail(), key));
    }

    public static void encryptProfile(TAProfile profile, SecretKey key) {
        if (profile == null) {
            return;
        }
        String phone = profile.getPhone();
        if (phone != null && !phone.isBlank()) {
            profile.setPhone(FieldEncryption.encrypt(phone, key));
        }
        String email = profile.getEmail();
        if (email != null && !email.isBlank()) {
            profile.setEmail(FieldEncryption.encrypt(email, key));
        }
    }

    public static void decryptApplication(RecruitmentApplication app, SecretKey key) {
        if (app == null) {
            return;
        }
        app.setCvFilePath(FieldEncryption.decrypt(app.getCvFilePath(), key));
        app.setCvSnapshotPath(FieldEncryption.decrypt(app.getCvSnapshotPath(), key));
    }

    public static void encryptApplication(RecruitmentApplication app, SecretKey key) {
        if (app == null) {
            return;
        }
        String cv = app.getCvFilePath();
        if (cv != null && !cv.isBlank()) {
            app.setCvFilePath(FieldEncryption.encrypt(cv, key));
        }
        String snap = app.getCvSnapshotPath();
        if (snap != null && !snap.isBlank()) {
            app.setCvSnapshotPath(FieldEncryption.encrypt(snap, key));
        }
    }
}
