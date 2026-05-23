package com.group58.recruit.repository;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import javax.crypto.SecretKey;

import com.group58.recruit.config.AppPaths;
import com.group58.recruit.model.TAProfile;
import com.group58.recruit.security.AppSecrets;
import com.group58.recruit.security.SensitiveDataCodec;

/**
 * Loads and saves {@link TAProfile} records in {@code data/profiles.json}.
 */
public final class TAProfileRepository {

    private static final String FILE_NAME = "profiles.json";

    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final Type listType = new TypeToken<List<TAProfile>>() {
    }.getType();

    /**
     * Resolves the JSON file path used to store TA profiles.
     */
    private Path filePath() {
        return AppPaths.dataDirectory().resolve(FILE_NAME);
    }

    /**
     * Loads every stored TA profile from disk.
     */
    public List<TAProfile> findAll() {
        Path path = filePath();
        if (!Files.isRegularFile(path)) {
            return new ArrayList<>();
        }
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            List<TAProfile> list = gson.fromJson(reader, listType);
            if (list == null) {
                return new ArrayList<>();
            }
            SecretKey key = AppSecrets.dataEncryptionKey();
            for (TAProfile profile : list) {
                SensitiveDataCodec.decryptProfile(profile, key);
            }
            return list;
        } catch (IOException e) {
            return new ArrayList<>();
        }
    }

    /**
     * Writes the supplied TA profiles back to disk.
     */
    public void saveAll(List<TAProfile> profiles) throws IOException {
        Path path = filePath();
        Files.createDirectories(path.getParent());
        SecretKey key = AppSecrets.dataEncryptionKey();
        for (TAProfile profile : profiles) {
            SensitiveDataCodec.encryptProfile(profile, key);
        }
        try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
            gson.toJson(profiles, listType, writer);
        } finally {
            for (TAProfile profile : profiles) {
                SensitiveDataCodec.decryptProfile(profile, key);
            }
        }
    }
}
