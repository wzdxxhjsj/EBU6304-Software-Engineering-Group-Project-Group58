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
import com.group58.recruit.config.AppPaths;
import com.group58.recruit.model.ReassignLog;

/**
 * Loads and saves admin reassignment audit rows in {@code data/reassign_logs.json}.
 */
public final class ReassignLogRepository {

    private static final String FILE_NAME = "reassign_logs.json";

    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final Type listType = new TypeToken<List<ReassignLog>>() {
    }.getType();

    private Path filePath() {
        return AppPaths.dataDirectory().resolve(FILE_NAME);
    }

    /**
     * Loads all reassignment audit rows from disk.
     *
     * @return all rows (empty when file missing)
     */
    public List<ReassignLog> findAll() {
        Path path = filePath();
        if (!Files.isRegularFile(path)) {
            return new ArrayList<>();
        }
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            List<ReassignLog> list = gson.fromJson(reader, listType);
            return list != null ? list : new ArrayList<>();
        } catch (IOException e) {
            return new ArrayList<>();
        }
    }

    /**
     * Writes the full log list to disk.
     *
     * @param logs full list to write
     * @throws IOException when the file cannot be written
     */
    public void saveAll(List<ReassignLog> logs) throws IOException {
        Path path = filePath();
        Files.createDirectories(path.getParent());
        try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
            gson.toJson(logs, listType, writer);
        }
    }
}
