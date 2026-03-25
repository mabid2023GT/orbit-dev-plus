package com.orbitdev.shared.project.controller;

import com.orbitdev.shared.exception.NotFoundException;
import com.orbitdev.shared.project.dto.FileUploadResponse;
import com.orbitdev.shared.project.dto.ProjectFileResponse;
import com.orbitdev.shared.project.model.ProjectFile;
import com.orbitdev.shared.project.service.FileStorageService;
import com.orbitdev.shared.project.service.FileUploadService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/projects/{projectId}/files")
public class ProjectFileController {

    private final FileUploadService fileUploadService;
    private final FileStorageService fileStorageService;

    public ProjectFileController(FileUploadService fileUploadService, FileStorageService fileStorageService) {
        this.fileUploadService = fileUploadService;
        this.fileStorageService = fileStorageService;
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> uploadFiles(
            @PathVariable UUID projectId,
            @RequestParam("files") List<MultipartFile> files) {

        List<ProjectFile> uploaded = fileUploadService.uploadFiles(projectId, files);
        List<ProjectFileResponse> responses = uploaded.stream()
                .map(ProjectFileResponse::from)
                .toList();

        FileUploadResponse response = new FileUploadResponse(projectId, responses, responses.size());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("data", response));
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> listFiles(@PathVariable UUID projectId) {
        List<ProjectFileResponse> files = fileUploadService.listFiles(projectId).stream()
                .map(ProjectFileResponse::from)
                .toList();
        return ResponseEntity.ok(Map.of("data", files));
    }

    @GetMapping("/{fileId}/download")
    public ResponseEntity<byte[]> downloadFile(@PathVariable UUID projectId, @PathVariable UUID fileId) {
        List<ProjectFile> files = fileUploadService.listFiles(projectId);
        ProjectFile file = files.stream()
                .filter(f -> f.getId().equals(fileId))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("FILE_NOT_FOUND", "File not found: " + fileId));

        if (file.getStoragePath() == null) {
            throw new NotFoundException("FILE_NOT_STORED",
                    "Original file is not available (uploaded before file storage was enabled)");
        }

        byte[] data = fileStorageService.loadByPath(file.getStoragePath());

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.getFilename() + "\"")
                .contentType(MediaType.parseMediaType(file.getContentType()))
                .contentLength(data.length)
                .body(data);
    }

    @DeleteMapping("/{fileId}")
    public ResponseEntity<Void> deleteFile(@PathVariable UUID projectId, @PathVariable UUID fileId) {
        fileUploadService.deleteFile(projectId, fileId);
        return ResponseEntity.noContent().build();
    }
}
