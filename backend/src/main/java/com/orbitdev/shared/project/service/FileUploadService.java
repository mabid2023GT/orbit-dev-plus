package com.orbitdev.shared.project.service;

import com.orbitdev.shared.exception.ConflictException;
import com.orbitdev.shared.exception.NotFoundException;
import com.orbitdev.shared.exception.ValidationException;
import com.orbitdev.shared.project.model.Project;
import com.orbitdev.shared.project.model.ProjectFile;
import com.orbitdev.shared.project.model.ProjectPhase;
import com.orbitdev.shared.project.repository.ProjectFileRepository;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class FileUploadService {

    private static final long MAX_FILE_SIZE = 50 * 1024 * 1024; // 50MB
    private static final int MAX_FILES_PER_PROJECT = 50;
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("txt", "md", "pdf");

    private final ProjectFileRepository projectFileRepository;
    private final ProjectService projectService;
    private final FileStorageService fileStorageService;

    public FileUploadService(ProjectFileRepository projectFileRepository, ProjectService projectService,
                             FileStorageService fileStorageService) {
        this.projectFileRepository = projectFileRepository;
        this.projectService = projectService;
        this.fileStorageService = fileStorageService;
    }

    @Transactional
    public List<ProjectFile> uploadFiles(UUID projectId, List<MultipartFile> files) {
        Project project = projectService.getProject(projectId);
        validateNotLocked(project);

        long existingCount = projectFileRepository.countByProjectId(projectId);
        if (existingCount + files.size() > MAX_FILES_PER_PROJECT) {
            throw new ValidationException("FILE_LIMIT_EXCEEDED",
                    "Maximum " + MAX_FILES_PER_PROJECT + " files per project. Currently have " + existingCount);
        }

        List<ProjectFile> uploaded = new ArrayList<>();
        for (MultipartFile file : files) {
            validateFile(file);
            String extractedText = extractText(file);

            ProjectFile projectFile = new ProjectFile();
            projectFile.setProjectId(projectId);
            projectFile.setFilename(file.getOriginalFilename());
            projectFile.setContentType(resolveContentType(file));
            projectFile.setFileSize(file.getSize());
            projectFile.setExtractedText(extractedText);

            ProjectFile saved = projectFileRepository.save(projectFile);

            try {
                String storagePath = fileStorageService.store(
                        projectId, saved.getId(), file.getOriginalFilename(), file.getBytes());
                saved.setStoragePath(storagePath);
                projectFileRepository.save(saved);
            } catch (IOException e) {
                throw new ValidationException("FILE_STORAGE_FAILED",
                        "Could not store file: " + file.getOriginalFilename());
            }

            uploaded.add(saved);
        }

        return uploaded;
    }

    public List<ProjectFile> listFiles(UUID projectId) {
        projectService.getProject(projectId);
        return projectFileRepository.findByProjectIdOrderByUploadedAtAsc(projectId);
    }

    @Transactional
    public void deleteFile(UUID projectId, UUID fileId) {
        Project project = projectService.getProject(projectId);
        validateNotLocked(project);

        ProjectFile file = projectFileRepository.findById(fileId)
                .orElseThrow(() -> new NotFoundException("FILE_NOT_FOUND", "File not found: " + fileId));

        if (!file.getProjectId().equals(projectId)) {
            throw new NotFoundException("FILE_NOT_FOUND", "File not found in this project");
        }

        fileStorageService.deleteByPath(file.getStoragePath());
        projectFileRepository.delete(file);
    }

    private void validateNotLocked(Project project) {
        ProjectPhase phase = project.getPhase();
        if (phase != ProjectPhase.REQUIREMENTS_EXTRACTION && phase != ProjectPhase.SPRINT_PLANNING) {
            throw new ConflictException("FILE_UPLOAD_LOCKED",
                    "Cannot modify files after requirements are confirmed");
        }
    }

    private void validateFile(MultipartFile file) {
        if (file.isEmpty()) {
            throw new ValidationException("File is empty");
        }

        if (file.getSize() > MAX_FILE_SIZE) {
            throw new ValidationException("FILE_TOO_LARGE",
                    "File '" + file.getOriginalFilename() + "' exceeds 50MB limit");
        }

        String extension = getExtension(file.getOriginalFilename());
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new ValidationException("FILE_UNSUPPORTED_TYPE",
                    "File type '." + extension + "' is not supported. Allowed: .txt, .md, .pdf");
        }
    }

    private String extractText(MultipartFile file) {
        String extension = getExtension(file.getOriginalFilename());
        try {
            return switch (extension) {
                case "txt", "md" -> new String(file.getBytes());
                case "pdf" -> extractPdfText(file);
                default -> throw new ValidationException("FILE_UNSUPPORTED_TYPE", "Unsupported file type");
            };
        } catch (IOException e) {
            throw new ValidationException("FILE_EXTRACTION_FAILED",
                    "Could not extract text from file: " + file.getOriginalFilename());
        }
    }

    private String extractPdfText(MultipartFile file) throws IOException {
        try (PDDocument document = Loader.loadPDF(file.getBytes())) {
            PDFTextStripper stripper = new PDFTextStripper();
            String text = stripper.getText(document);
            if (text == null || text.isBlank()) {
                throw new ValidationException("FILE_EXTRACTION_FAILED",
                        "PDF contains no extractable text (may be a scanned document)");
            }
            return text;
        }
    }

    private String resolveContentType(MultipartFile file) {
        String extension = getExtension(file.getOriginalFilename());
        return switch (extension) {
            case "txt" -> "text/plain";
            case "md" -> "text/markdown";
            case "pdf" -> "application/pdf";
            default -> "application/octet-stream";
        };
    }

    private String getExtension(String filename) {
        if (filename == null || !filename.contains(".")) {
            return "";
        }
        return filename.substring(filename.lastIndexOf('.') + 1).toLowerCase();
    }
}
