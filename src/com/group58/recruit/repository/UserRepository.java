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
import com.group58.recruit.model.User;
import com.group58.recruit.security.AppSecrets;
import com.group58.recruit.security.SensitiveDataCodec;

/**
 * Loads and saves {@link User} list in {@code data/users.json}.
 */
public final class UserRepository {

    private static final String FILE_NAME = "users.json";

    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final Type listType = new TypeToken<List<User>>() {
    }.getType();

    private Path filePath() {
        return AppPaths.dataDirectory().resolve(FILE_NAME);
    }

    /**
     * Loads all users from disk.
     *
     * @return all users (empty when file missing)
     */
    public List<User> findAll() {
        Path path = filePath();
        if (!Files.isRegularFile(path)) {
            return new ArrayList<>();
        }
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            List<User> list = gson.fromJson(reader, listType);
            if (list == null) {
                return new ArrayList<>();
            }
            SecretKey key = AppSecrets.dataEncryptionKey();
            for (User user : list) {
                SensitiveDataCodec.decryptUser(user, key);
            }
            return list;
        } catch (IOException e) {
            return new ArrayList<>();
        }
    }

    /**
     * Writes the full user list to disk.
     *
     * @param users full list to write
     * @throws IOException when the file cannot be written
     */
    public void saveAll(List<User> users) throws IOException {
        Path path = filePath();
        Files.createDirectories(path.getParent());
        SecretKey key = AppSecrets.dataEncryptionKey();
        for (User user : users) {
            SensitiveDataCodec.encryptUser(user, key);
        }
        try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
            gson.toJson(users, listType, writer);
        } finally {
            for (User user : users) {
                SensitiveDataCodec.decryptUser(user, key);
            }
        }
    }
}
