package com.orbitdev.shared.project.dto;

import com.orbitdev.shared.project.model.ProjectFile;

import java.time.Instant;
import java.util.UUID;

public record ProjectFileResponse(
        UUID id,
        String filename,
        String contentType,
        long fileSize,
        int extractedTextLength,
        boolean hasStoredFile,
        Instant uploadedAt
) {

    public static ProjectFileResponse from(ProjectFile file) {
        return new ProjectFileResponse(
                file.getId(),
                file.getFilename(),
                file.getContentType(),
                file.getFileSize(),
                file.getExtractedText() != null ? file.getExtractedText().length() : 0,
                file.getStoragePath() != null,
                file.getUploadedAt()
        );
    }
}
