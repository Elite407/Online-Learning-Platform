package com.olp.controller;

import com.olp.dto.CourseChallengeAdminResponse;
import com.olp.dto.CourseChallengeRequest;
import com.olp.dto.CourseGamificationRulesRequest;
import com.olp.dto.CourseGamificationRulesResponse;
import com.olp.dto.CourseGamificationTogglesRequest;
import com.olp.dto.GamificationAdminLimitsDto;
import com.olp.entity.User;
import com.olp.service.InstructorGamificationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Step 65 / FR-I51 & Step 66 / FR-I52 — Instructor & Admin Gamification Configuration Controller.
 * Manages per-course points/badges/streak rules within admin limits, leaderboard & challenge toggles,
 * leaderboard privacy alias settings, and per-course challenge configuration.
 */
@RestController
@RequestMapping("/api")
public class InstructorGamificationController {

    private final InstructorGamificationService gamificationService;

    public InstructorGamificationController(InstructorGamificationService gamificationService) {
        this.gamificationService = gamificationService;
    }

    // =========================================================================
    // FR-I51: Admin Platform Limits
    // =========================================================================

    @GetMapping("/admin/gamification/limits")
    @PreAuthorize("hasRole('admin') or hasRole('instructor')")
    public ResponseEntity<GamificationAdminLimitsDto> getAdminLimits() {
        return ResponseEntity.ok(gamificationService.getAdminLimits());
    }

    @PutMapping("/admin/gamification/limits")
    @PreAuthorize("hasRole('admin')")
    public ResponseEntity<GamificationAdminLimitsDto> updateAdminLimits(
            @RequestBody GamificationAdminLimitsDto request,
            Authentication authentication) {
        User admin = gamificationService.resolveUser(authentication);
        return ResponseEntity.ok(gamificationService.updateAdminLimits(admin, request));
    }

    // =========================================================================
    // FR-I51: Per-Course Gamification Rules Form
    // =========================================================================

    @GetMapping("/instructor/courses/{courseId}/gamification/rules")
    @PreAuthorize("hasRole('instructor') or hasRole('admin')")
    public ResponseEntity<CourseGamificationRulesResponse> getCourseRules(
            @PathVariable Integer courseId,
            Authentication authentication) {
        User actor = gamificationService.resolveUser(authentication);
        return ResponseEntity.ok(gamificationService.getCourseRules(actor, courseId));
    }

    @PutMapping("/instructor/courses/{courseId}/gamification/rules")
    @PreAuthorize("hasRole('instructor') or hasRole('admin')")
    public ResponseEntity<CourseGamificationRulesResponse> upsertCourseRules(
            @PathVariable Integer courseId,
            @RequestBody CourseGamificationRulesRequest request,
            Authentication authentication) {
        User actor = gamificationService.resolveUser(authentication);
        return ResponseEntity.ok(gamificationService.upsertCourseRules(actor, courseId, request));
    }

    // =========================================================================
    // FR-I52: Per-Course Leaderboards & Challenges Toggles + Alias Privacy
    // =========================================================================

    @GetMapping("/instructor/courses/{courseId}/gamification/toggles")
    @PreAuthorize("hasRole('instructor') or hasRole('admin')")
    public ResponseEntity<Map<String, Object>> getCourseToggles(
            @PathVariable Integer courseId,
            Authentication authentication) {
        User actor = gamificationService.resolveUser(authentication);
        return ResponseEntity.ok(gamificationService.getCourseToggles(actor, courseId));
    }

    @PatchMapping("/instructor/courses/{courseId}/gamification/toggles")
    @PreAuthorize("hasRole('instructor') or hasRole('admin')")
    public ResponseEntity<Map<String, Object>> updateCourseToggles(
            @PathVariable Integer courseId,
            @RequestBody CourseGamificationTogglesRequest request,
            Authentication authentication) {
        User actor = gamificationService.resolveUser(authentication);
        return ResponseEntity.ok(gamificationService.updateCourseToggles(actor, courseId, request));
    }

    // =========================================================================
    // FR-I52: Per-Course Learning Challenge Configuration (Name, Goal, Dates)
    // =========================================================================

    @GetMapping("/instructor/courses/{courseId}/gamification/challenges")
    @PreAuthorize("hasRole('instructor') or hasRole('admin')")
    public ResponseEntity<List<CourseChallengeAdminResponse>> listCourseChallenges(
            @PathVariable Integer courseId,
            Authentication authentication) {
        User actor = gamificationService.resolveUser(authentication);
        return ResponseEntity.ok(gamificationService.listCourseChallenges(actor, courseId));
    }

    @PostMapping("/instructor/courses/{courseId}/gamification/challenges")
    @PreAuthorize("hasRole('instructor') or hasRole('admin')")
    public ResponseEntity<CourseChallengeAdminResponse> createCourseChallenge(
            @PathVariable Integer courseId,
            @RequestBody CourseChallengeRequest request,
            Authentication authentication) {
        User actor = gamificationService.resolveUser(authentication);
        CourseChallengeAdminResponse created = gamificationService.createCourseChallenge(actor, courseId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/instructor/courses/{courseId}/gamification/challenges/{challengeId}")
    @PreAuthorize("hasRole('instructor') or hasRole('admin')")
    public ResponseEntity<CourseChallengeAdminResponse> updateCourseChallenge(
            @PathVariable Integer courseId,
            @PathVariable Integer challengeId,
            @RequestBody CourseChallengeRequest request,
            Authentication authentication) {
        User actor = gamificationService.resolveUser(authentication);
        return ResponseEntity.ok(gamificationService.updateCourseChallenge(actor, courseId, challengeId, request));
    }

    @PatchMapping("/instructor/courses/{courseId}/gamification/challenges/{challengeId}/toggle")
    @PreAuthorize("hasRole('instructor') or hasRole('admin')")
    public ResponseEntity<CourseChallengeAdminResponse> toggleCourseChallenge(
            @PathVariable Integer courseId,
            @PathVariable Integer challengeId,
            Authentication authentication) {
        User actor = gamificationService.resolveUser(authentication);
        return ResponseEntity.ok(gamificationService.toggleCourseChallenge(actor, courseId, challengeId));
    }

    @DeleteMapping("/instructor/courses/{courseId}/gamification/challenges/{challengeId}")
    @PreAuthorize("hasRole('instructor') or hasRole('admin')")
    public ResponseEntity<Map<String, Object>> deleteCourseChallenge(
            @PathVariable Integer courseId,
            @PathVariable Integer challengeId,
            Authentication authentication) {
        User actor = gamificationService.resolveUser(authentication);
        gamificationService.deleteCourseChallenge(actor, courseId, challengeId);
        return ResponseEntity.ok(Map.of("deleted", true, "challengeId", challengeId));
    }
}
