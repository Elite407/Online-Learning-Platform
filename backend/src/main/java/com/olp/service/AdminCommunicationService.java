package com.olp.service;

import com.olp.dto.*;
import com.olp.entity.Enrollment;
import com.olp.entity.NotificationTemplate;
import com.olp.entity.PlatformAnnouncement;
import com.olp.entity.User;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Service for Phase 3 Admin Communication:
 * - ADM-031 (FR-A28): Automated notification templates CRUD & placeholder rendering
 * - ADM-030 (FR-A27): Platform-wide and segmented broadcast announcements
 */
@Service
public class AdminCommunicationService {

    private static final Set<String> ALLOWED_CHANNELS = Set.of("EMAIL", "IN_APP", "BOTH");
    private static final Set<String> ALLOWED_SEGMENTS = Set.of("ALL", "STUDENTS", "INSTRUCTORS", "ADMINS", "COURSE");

    private final NotificationTemplateRepository templateRepository;
    private final PlatformAnnouncementRepository announcementRepository;
    private final UserRepository userRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final NotificationService notificationService;
    private final AdminAuditService adminAuditService;

    @Autowired
    public AdminCommunicationService(
            NotificationTemplateRepository templateRepository,
            PlatformAnnouncementRepository announcementRepository,
            UserRepository userRepository,
            @Autowired(required = false) EnrollmentRepository enrollmentRepository,
            @Autowired(required = false) NotificationService notificationService,
            @Autowired(required = false) AdminAuditService adminAuditService) {
        this.templateRepository = templateRepository;
        this.announcementRepository = announcementRepository;
        this.userRepository = userRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.notificationService = notificationService;
        this.adminAuditService = adminAuditService;
    }

    // =========================================================================
    // ADM-031: Automated Notification Templates
    // =========================================================================

    @Transactional(readOnly = true)
    public List<NotificationTemplateResponse> listTemplates() {
        return templateRepository.findAllByOrderByTemplateKeyAsc().stream()
                .map(this::toTemplateResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public NotificationTemplateResponse getTemplate(String templateKey) {
        String key = normalizeTemplateKey(templateKey);
        NotificationTemplate template = templateRepository.findByTemplateKey(key)
                .orElseThrow(() -> new ResourceNotFoundException("Notification template not found: " + key));
        return toTemplateResponse(template);
    }

    @Transactional
    public NotificationTemplateResponse upsertTemplate(User actor, String templateKey, NotificationTemplateRequest request) {
        String key = normalizeTemplateKey(templateKey);
        if (request == null || request.getSubject() == null || request.getSubject().isBlank()
                || request.getBodyTemplate() == null || request.getBodyTemplate().isBlank()) {
            throw new IllegalArgumentException("subject and bodyTemplate are required");
        }
        String channel = request.getChannel() != null && !request.getChannel().isBlank()
                ? request.getChannel().trim().toUpperCase(Locale.ROOT)
                : "BOTH";
        if (!ALLOWED_CHANNELS.contains(channel)) {
            throw new IllegalArgumentException("Channel must be EMAIL, IN_APP, or BOTH");
        }

        String name = (request.getName() != null && !request.getName().isBlank())
                ? request.getName().trim()
                : key;

        NotificationTemplate template = templateRepository.findByTemplateKey(key)
                .orElseGet(() -> new NotificationTemplate(key, name, channel,
                        request.getSubject().trim(), request.getBodyTemplate(),
                        request.getPlaceholders(), true, actor));

        template.setName(name);
        template.setChannel(channel);
        template.setSubject(request.getSubject().trim());
        template.setBodyTemplate(request.getBodyTemplate());
        if (request.getPlaceholders() != null) {
            template.setPlaceholders(request.getPlaceholders().trim());
        }
        if (request.getActive() != null) {
            template.setActive(request.getActive());
        }
        template.setUpdatedBy(actor);

        NotificationTemplate saved = templateRepository.save(template);
        if (adminAuditService != null) {
            adminAuditService.recordLog(actor, "NOTIFICATION_TEMPLATE_UPDATED", "TEMPLATE", key,
                    saved.getName(), "Updated notification template (" + channel + ")", null, null, null);
        }
        return toTemplateResponse(saved);
    }

    @Transactional(readOnly = true)
    public Map<String, String> renderTemplatePreview(String templateKey, Map<String, String> variables) {
        String key = normalizeTemplateKey(templateKey);
        NotificationTemplate template = templateRepository.findByTemplateKey(key)
                .orElseThrow(() -> new ResourceNotFoundException("Notification template not found: " + key));
        String renderedSubject = applyPlaceholders(template.getSubject(), variables);
        String renderedBody = applyPlaceholders(template.getBodyTemplate(), variables);
        return Map.of("templateKey", key, "subject", renderedSubject, "body", renderedBody);
    }

    // =========================================================================
    // ADM-030: Platform-Wide Broadcast Announcements
    // =========================================================================

    @Transactional(readOnly = true)
    public List<PlatformAnnouncementResponse> listAnnouncements() {
        return announcementRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(this::toAnnouncementResponse)
                .toList();
    }

    @Transactional
    public PlatformAnnouncementResponse broadcastAnnouncement(User actor, PlatformAnnouncementRequest request) {
        if (request == null || request.getTitle() == null || request.getTitle().isBlank()
                || request.getContent() == null || request.getContent().isBlank()) {
            throw new IllegalArgumentException("Announcement title and content are required");
        }

        String segment = (request.getTargetSegment() != null && !request.getTargetSegment().isBlank())
                ? request.getTargetSegment().trim().toUpperCase(Locale.ROOT)
                : "ALL";
        if (!ALLOWED_SEGMENTS.contains(segment)) {
            throw new IllegalArgumentException("targetSegment must be ALL, STUDENTS, INSTRUCTORS, ADMINS, or COURSE");
        }
        if ("COURSE".equals(segment) && request.getTargetCourseId() == null) {
            throw new IllegalArgumentException("targetCourseId is required when targetSegment is COURSE");
        }

        List<User> recipients = resolveRecipients(segment, request.getTargetCourseId());
        boolean sendEmail = Boolean.TRUE.equals(request.getSendEmail());

        if (notificationService != null && !recipients.isEmpty()) {
            NotificationPayload payload = new NotificationPayload(
                    request.getTitle().trim(),
                    request.getContent().trim(),
                    "/announcements",
                    sendEmail
            );
            notificationService.notifyUsers(recipients, "PLATFORM_ANNOUNCEMENT", payload);
        }

        LocalDateTime now = LocalDateTime.now();
        PlatformAnnouncement announcement = new PlatformAnnouncement(
                request.getTitle().trim(),
                request.getContent().trim(),
                segment,
                request.getTargetCourseId(),
                sendEmail,
                "SENT",
                recipients.size(),
                actor,
                now
        );
        PlatformAnnouncement saved = announcementRepository.save(announcement);

        if (adminAuditService != null) {
            adminAuditService.recordLog(actor, "PLATFORM_ANNOUNCEMENT_SENT", "ANNOUNCEMENT",
                    String.valueOf(saved.getId()), saved.getTitle(),
                    "Broadcast to segment " + segment + " (" + recipients.size() + " recipients)",
                    null, "SENT", null);
        }
        return toAnnouncementResponse(saved);
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private List<User> resolveRecipients(String segment, Integer courseId) {
        if ("COURSE".equals(segment)) {
            if (enrollmentRepository == null) {
                return List.of();
            }
            return enrollmentRepository.findByCourseId(courseId).stream()
                    .map(Enrollment::getStudent)
                    .filter(Objects::nonNull)
                    .filter(u -> !u.isDeleted() && "active".equalsIgnoreCase(u.getAccountStatus()))
                    .toList();
        }

        return userRepository.findAll().stream()
                .filter(u -> !u.isDeleted() && "active".equalsIgnoreCase(u.getAccountStatus()))
                .filter(u -> switch (segment) {
                    case "STUDENTS" -> "student".equalsIgnoreCase(u.getRole());
                    case "INSTRUCTORS" -> "instructor".equalsIgnoreCase(u.getRole());
                    case "ADMINS" -> "admin".equalsIgnoreCase(u.getRole()) || "sub_admin".equalsIgnoreCase(u.getRole());
                    default -> true;
                })
                .toList();
    }

    private String normalizeTemplateKey(String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("templateKey is required");
        }
        return key.trim().toUpperCase(Locale.ROOT).replace("-", "_").replace(" ", "_");
    }

    private String applyPlaceholders(String text, Map<String, String> variables) {
        if (text == null || variables == null || variables.isEmpty()) {
            return text;
        }
        String result = text;
        for (Map.Entry<String, String> entry : variables.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                result = result.replace("{{" + entry.getKey() + "}}", entry.getValue());
            }
        }
        return result;
    }

    private NotificationTemplateResponse toTemplateResponse(NotificationTemplate t) {
        return new NotificationTemplateResponse(
                t.getId(), t.getTemplateKey(), t.getName(), t.getChannel(),
                t.getSubject(), t.getBodyTemplate(), t.getPlaceholders(),
                t.isActive(), t.getUpdatedAt()
        );
    }

    private PlatformAnnouncementResponse toAnnouncementResponse(PlatformAnnouncement a) {
        return new PlatformAnnouncementResponse(
                a.getId(), a.getTitle(), a.getContent(), a.getTargetSegment(),
                a.getTargetCourseId(), a.isSendEmail(), a.getStatus(),
                a.getRecipientCount(), a.getSentAt(), a.getCreatedAt()
        );
    }
}
