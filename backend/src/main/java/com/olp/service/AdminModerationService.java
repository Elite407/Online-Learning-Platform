package com.olp.service;

import com.olp.dto.*;
import com.olp.entity.*;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Service for Phase 4 Content Moderation:
 * - ADM-035 (FR-A11): Review flagged courses, discussions, replies, and reviews
 * - ADM-037 (FR-A13): Moderation queue prioritized by severity and age
 * - ADM-036 (FR-A12): Remove or edit policy-violating content
 * - ADM-038 (FR-A14): Notify content author when moderation action is taken
 */
@Service
public class AdminModerationService {

    private static final Set<String> ALLOWED_TARGETS = Set.of("COURSE", "DISCUSSION", "DISCUSSION_REPLY", "REVIEW");

    private final ContentReportRepository reportRepository;
    private final CourseRepository courseRepository;
    private final CourseDiscussionRepository discussionRepository;
    private final DiscussionReplyRepository replyRepository;
    private final ReviewRepository reviewRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final AdminAuditService adminAuditService;

    @Autowired
    public AdminModerationService(
            ContentReportRepository reportRepository,
            CourseRepository courseRepository,
            CourseDiscussionRepository discussionRepository,
            DiscussionReplyRepository replyRepository,
            ReviewRepository reviewRepository,
            UserRepository userRepository,
            @Autowired(required = false) NotificationService notificationService,
            @Autowired(required = false) AdminAuditService adminAuditService) {
        this.reportRepository = reportRepository;
        this.courseRepository = courseRepository;
        this.discussionRepository = discussionRepository;
        this.replyRepository = replyRepository;
        this.reviewRepository = reviewRepository;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
        this.adminAuditService = adminAuditService;
    }

    @Transactional
    public ContentReportResponse reportContent(User reporter, ContentReportRequest request) {
        if (reporter == null) {
            throw new IllegalArgumentException("Authenticated reporter is required");
        }
        if (request == null || request.getTargetId() == null
                || request.getReason() == null || request.getReason().isBlank()) {
            throw new IllegalArgumentException("targetType, targetId, and reason are required");
        }
        String targetType = normalizeTargetType(request.getTargetType());
        String severity = normalizeSeverity(request.getSeverity());
        int severityRank = severityToRank(severity);

        User author = resolveAuthor(targetType, request.getTargetId());
        ContentReport report = new ContentReport(
                targetType,
                request.getTargetId(),
                author,
                reporter,
                request.getReason().trim(),
                severity,
                severityRank
        );
        ContentReport saved = reportRepository.save(report);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<ContentReportResponse> getModerationQueue(String status, String targetType, String severity) {
        String s = (status != null && !status.isBlank()) ? status.trim().toUpperCase(Locale.ROOT) : "PENDING";
        String t = (targetType != null && !targetType.isBlank()) ? normalizeTargetType(targetType) : null;
        String sev = (severity != null && !severity.isBlank()) ? normalizeSeverity(severity) : null;

        return reportRepository.findQueuePrioritized(s, t, sev).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ContentReportResponse getReportDetails(Integer reportId) {
        ContentReport report = reportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("Content report not found: " + reportId));
        return toResponse(report);
    }

    @Transactional
    public ContentReportResponse moderateContent(User admin, Integer reportId, ModerationActionRequest request) {
        if (request == null || request.getAction() == null || request.getAction().isBlank()) {
            throw new IllegalArgumentException("Moderation action (REMOVE, EDIT, DISMISS) is required");
        }
        String action = request.getAction().trim().toUpperCase(Locale.ROOT);
        if (!Set.of("REMOVE", "EDIT", "DISMISS").contains(action)) {
            throw new IllegalArgumentException("Invalid moderation action: " + action);
        }

        ContentReport report = reportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("Content report not found: " + reportId));

        String reason = (request.getReason() != null && !request.getReason().isBlank())
                ? request.getReason().trim()
                : "Policy compliance moderation";
        String prevStatus = report.getStatus();

        switch (action) {
            case "REMOVE" -> {
                applyRemoval(report.getTargetType(), report.getTargetId(), reason);
                report.setStatus("REMOVED");
            }
            case "EDIT" -> {
                if ((request.getEditedTitle() == null || request.getEditedTitle().isBlank())
                        && (request.getEditedContent() == null || request.getEditedContent().isBlank())) {
                    throw new IllegalArgumentException("editedTitle or editedContent is required for EDIT action");
                }
                applyEdit(report.getTargetType(), report.getTargetId(),
                        request.getEditedTitle(), request.getEditedContent());
                report.setStatus("EDITED");
            }
            case "DISMISS" -> report.setStatus("DISMISSED");
        }

        report.setModerator(admin);
        report.setModeratorNotes(reason);
        report.setResolvedAt(LocalDateTime.now());
        ContentReport saved = reportRepository.save(report);

        if (adminAuditService != null) {
            adminAuditService.recordLog(admin, "CONTENT_" + saved.getStatus(), report.getTargetType(),
                    String.valueOf(report.getTargetId()), "Report #" + report.getId(),
                    "Moderation action " + action + ": " + reason, prevStatus, saved.getStatus(), null);
        }

        // ADM-038: Notify content author when content is removed or edited
        if (!"DISMISS".equals(action) && notificationService != null && report.getAuthor() != null) {
            NotificationPayload payload = new NotificationPayload(
                    "Content Moderation Notice",
                    "Your " + report.getTargetType().toLowerCase().replace("_", " ")
                            + " (ID " + report.getTargetId() + ") was " + saved.getStatus().toLowerCase()
                            + " by an administrator. Reason: " + reason,
                    "/notifications",
                    true
            );
            notificationService.notify(report.getAuthor(), "CONTENT_MODERATION", payload);
        }

        return toResponse(saved);
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private User resolveAuthor(String targetType, Integer targetId) {
        return switch (targetType) {
            case "COURSE" -> courseRepository.findById(targetId)
                    .orElseThrow(() -> new ResourceNotFoundException("Course not found: " + targetId))
                    .getInstructor();
            case "DISCUSSION" -> discussionRepository.findById(targetId)
                    .orElseThrow(() -> new ResourceNotFoundException("Discussion not found: " + targetId))
                    .getStudent();
            case "DISCUSSION_REPLY" -> replyRepository.findById(targetId)
                    .orElseThrow(() -> new ResourceNotFoundException("Discussion reply not found: " + targetId))
                    .getUser();
            case "REVIEW" -> {
                Review review = reviewRepository.findById(targetId)
                        .orElseThrow(() -> new ResourceNotFoundException("Review not found: " + targetId));
                yield userRepository.findById(review.getStudentId()).orElse(null);
            }
            default -> throw new IllegalArgumentException("Unsupported targetType: " + targetType);
        };
    }

    private void applyRemoval(String targetType, Integer targetId, String reason) {
        switch (targetType) {
            case "COURSE" -> {
                Course c = courseRepository.findById(targetId)
                        .orElseThrow(() -> new ResourceNotFoundException("Course not found: " + targetId));
                c.setStatus(CourseStatus.DRAFT);
                c.setRejectionReason("Moderation removal: " + reason);
                courseRepository.save(c);
            }
            case "DISCUSSION" -> {
                CourseDiscussion d = discussionRepository.findById(targetId)
                        .orElseThrow(() -> new ResourceNotFoundException("Discussion not found: " + targetId));
                discussionRepository.delete(d);
            }
            case "DISCUSSION_REPLY" -> {
                DiscussionReply r = replyRepository.findById(targetId)
                        .orElseThrow(() -> new ResourceNotFoundException("Discussion reply not found: " + targetId));
                replyRepository.delete(r);
            }
            case "REVIEW" -> {
                Review rev = reviewRepository.findById(targetId)
                        .orElseThrow(() -> new ResourceNotFoundException("Review not found: " + targetId));
                reviewRepository.delete(rev);
            }
        }
    }

    private void applyEdit(String targetType, Integer targetId, String editedTitle, String editedContent) {
        switch (targetType) {
            case "COURSE" -> {
                Course c = courseRepository.findById(targetId)
                        .orElseThrow(() -> new ResourceNotFoundException("Course not found: " + targetId));
                if (editedTitle != null && !editedTitle.isBlank()) c.setTitle(editedTitle.trim());
                if (editedContent != null && !editedContent.isBlank()) c.setDescription(editedContent.trim());
                courseRepository.save(c);
            }
            case "DISCUSSION" -> {
                CourseDiscussion d = discussionRepository.findById(targetId)
                        .orElseThrow(() -> new ResourceNotFoundException("Discussion not found: " + targetId));
                if (editedTitle != null && !editedTitle.isBlank()) d.setTitle(editedTitle.trim());
                if (editedContent != null && !editedContent.isBlank()) d.setContent(editedContent.trim());
                discussionRepository.save(d);
            }
            case "DISCUSSION_REPLY" -> {
                DiscussionReply r = replyRepository.findById(targetId)
                        .orElseThrow(() -> new ResourceNotFoundException("Discussion reply not found: " + targetId));
                if (editedContent != null && !editedContent.isBlank()) r.setContent(editedContent.trim());
                replyRepository.save(r);
            }
            case "REVIEW" -> {
                Review rev = reviewRepository.findById(targetId)
                        .orElseThrow(() -> new ResourceNotFoundException("Review not found: " + targetId));
                if (editedContent != null && !editedContent.isBlank()) rev.setComment(editedContent.trim());
                reviewRepository.save(rev);
            }
        }
    }

    private String resolvePreview(String targetType, Integer targetId) {
        return switch (targetType) {
            case "COURSE" -> courseRepository.findById(targetId).map(Course::getTitle).orElse("[Deleted Course]");
            case "DISCUSSION" -> discussionRepository.findById(targetId).map(CourseDiscussion::getTitle).orElse("[Deleted Discussion]");
            case "DISCUSSION_REPLY" -> replyRepository.findById(targetId).map(DiscussionReply::getContent).orElse("[Deleted Reply]");
            case "REVIEW" -> reviewRepository.findById(targetId).map(Review::getComment).orElse("[Deleted Review]");
            default -> "";
        };
    }

    private String normalizeTargetType(String type) {
        if (type == null || type.isBlank()) {
            throw new IllegalArgumentException("targetType is required");
        }
        String normalized = type.trim().toUpperCase(Locale.ROOT).replace("-", "_");
        if (!ALLOWED_TARGETS.contains(normalized)) {
            throw new IllegalArgumentException("targetType must be COURSE, DISCUSSION, DISCUSSION_REPLY, or REVIEW");
        }
        return normalized;
    }

    private String normalizeSeverity(String severity) {
        if (severity == null || severity.isBlank()) {
            return "MEDIUM";
        }
        String normalized = severity.trim().toUpperCase(Locale.ROOT);
        if (!Set.of("LOW", "MEDIUM", "HIGH", "CRITICAL").contains(normalized)) {
            throw new IllegalArgumentException("severity must be LOW, MEDIUM, HIGH, or CRITICAL");
        }
        return normalized;
    }

    private int severityToRank(String severity) {
        return switch (severity) {
            case "CRITICAL" -> 4;
            case "HIGH" -> 3;
            case "MEDIUM" -> 2;
            default -> 1;
        };
    }

    private ContentReportResponse toResponse(ContentReport r) {
        return new ContentReportResponse(
                r.getId(),
                r.getTargetType(),
                r.getTargetId(),
                resolvePreview(r.getTargetType(), r.getTargetId()),
                r.getAuthor() != null ? r.getAuthor().getId() : null,
                r.getAuthor() != null ? r.getAuthor().getName() : null,
                r.getReporter() != null ? r.getReporter().getId() : null,
                r.getReason(),
                r.getSeverity(),
                r.getSeverityRank(),
                r.getStatus(),
                r.getModeratorNotes(),
                r.getResolvedAt(),
                r.getCreatedAt()
        );
    }
}
