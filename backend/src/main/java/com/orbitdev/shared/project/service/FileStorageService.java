package com.orbitdev.shared.project.service;

import com.orbitdev.shared.exception.ValidationException;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;

@Service
public class FileStorageService {

    private static final Logger log = LoggerFactory.getLogger(FileStorageService.class);

    private final Path uploadDir;

    public FileStorageService(@Value("${orbitdev.storage.upload-dir:./data/uploads}") String uploadDirPath) {
        this.uploadDir = Paths.get(uploadDirPath).toAbsolutePath().normalize();
    }

    @PostConstruct
    void init() {
        try {
            Files.createDirectories(uploadDir);
            log.info("File storage directory: {}", uploadDir);
        } catch (IOException e) {
            throw new RuntimeException("Could not create upload directory: " + uploadDir, e);
        }
    }

    public String store(UUID projectId, UUID fileId, String filename, byte[] data) {
        String sanitized = sanitizeFilename(filename);
        String relativePath = projectId.toString() + "/" + fileId.toString() + "_" + sanitized;
        Path target = resolve(relativePath);

        try {
            Files.createDirectories(target.getParent());
            Files.write(target, data);
            log.debug("Stored file: {}", relativePath);
            return relativePath;
        } catch (IOException e) {
            throw new ValidationException("FILE_STORAGE_FAILED",
                    "Could not store file: " + filename);
        }
    }

    public byte[] load(UUID projectId, UUID fileId, String filename) {
        String sanitized = sanitizeFilename(filename);
        String relativePath = projectId.toString() + "/" + fileId.toString() + "_" + sanitized;
        Path target = resolve(relativePath);

        try {
            return Files.readAllBytes(target);
        } catch (IOException e) {
            throw new ValidationException("FILE_NOT_FOUND",
                    "File not found on disk: " + filename);
        }
    }

    public byte[] loadByPath(String storagePath) {
        Path target = resolve(storagePath);
        try {
            return Files.readAllBytes(target);
        } catch (IOException e) {
            throw new ValidationException("FILE_NOT_FOUND",
                    "File not found on disk");
        }
    }

    public void delete(UUID projectId, UUID fileId, String filename) {
        String sanitized = sanitizeFilename(filename);
        String relativePath = projectId.toString() + "/" + fileId.toString() + "_" + sanitized;
        Path target = resolve(relativePath);

        try {
            Files.deleteIfExists(target);
            log.debug("Deleted file: {}", relativePath);
        } catch (IOException e) {
            log.warn("Could not delete file: {}", relativePath, e);
        }
    }

    public void deleteByPath(String storagePath) {
        if (storagePath == null) return;
        Path target = resolve(storagePath);
        try {
            Files.deleteIfExists(target);
        } catch (IOException e) {
            log.warn("Could not delete file: {}", storagePath, e);
        }
    }

    public void deleteProjectDir(UUID projectId) {
        Path projectDir = uploadDir.resolve(projectId.toString()).normalize();
        if (!projectDir.startsWith(uploadDir)) return;

        try {
            if (Files.exists(projectDir)) {
                try (var walk = Files.walk(projectDir)) {
                    walk.sorted(java.util.Comparator.reverseOrder())
                            .forEach(path -> {
                                try { Files.deleteIfExists(path); } catch (IOException ignored) {}
                            });
                }
                log.debug("Deleted project directory: {}", projectId);
            }
        } catch (IOException e) {
            log.warn("Could not delete project directory: {}", projectId, e);
        }
    }

    private Path resolve(String relativePath) {
        Path target = uploadDir.resolve(relativePath).normalize();
        if (!target.startsWith(uploadDir)) {
            throw new ValidationException("FILE_STORAGE_FAILED", "Invalid file path");
        }
        return target;
    }

    private String sanitizeFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            return "unnamed";
        }
        return filename.replaceAll("[^a-zA-Z0-9._-]", "_");
    }
}
