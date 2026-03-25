package com.orbitdev.shared.project.dto;

import java.util.List;
import java.util.UUID;

public record FileUploadResponse(
        UUID projectId,
        List<ProjectFileResponse> uploadedFiles,
        int totalFiles
) {}
