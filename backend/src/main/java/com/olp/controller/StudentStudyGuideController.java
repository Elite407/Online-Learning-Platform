package com.olp.controller;

import com.olp.dto.AiSynthesisResponse;
import com.olp.entity.AiLectureSynthesis;
import com.olp.entity.Lesson;
import com.olp.repository.AiLectureSynthesisRepository;
import com.olp.repository.LessonRepository;
import com.olp.service.LlmOrchestrationService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping({"/api/student", "/api/students"})
@PreAuthorize("hasAnyRole('student', 'admin', 'instructor')")
public class StudentStudyGuideController {

    private final AiLectureSynthesisRepository synthesisRepository;
    private final LessonRepository lessonRepository;
    private final LlmOrchestrationService orchestrationService;

    public StudentStudyGuideController(AiLectureSynthesisRepository synthesisRepository,
                                       LessonRepository lessonRepository,
                                       LlmOrchestrationService orchestrationService) {
        this.synthesisRepository = synthesisRepository;
        this.lessonRepository = lessonRepository;
        this.orchestrationService = orchestrationService;
    }

    /**
     * GET /api/student/lessons/study-guides?courseId={courseId}
     * Lists released lessons in a course that have a published AI study guide.
     */
    @GetMapping("/lessons/study-guides")
    public ResponseEntity<List<Map<String, Object>>> listPublishedStudyGuides(
            @RequestParam Integer courseId) {
        LocalDateTime now = LocalDateTime.now();
        List<Lesson> releasedLessons = lessonRepository.findByCourseId(courseId).stream()
                .filter(l -> Boolean.TRUE.equals(l.getIsReleased())
                        || l.getReleaseAt() == null
                        || !l.getReleaseAt().isAfter(now))
                .toList();

        if (releasedLessons.isEmpty()) {
            return ResponseEntity.ok(List.of());
        }

        List<Integer> lessonIds = releasedLessons.stream().map(Lesson::getId).toList();
        Set<Integer> publishedIds = new HashSet<>(synthesisRepository.findPublishedLessonIdsIn(lessonIds));

        List<Map<String, Object>> result = releasedLessons.stream()
                .filter(l -> publishedIds.contains(l.getId()))
                .map(l -> Map.<String, Object>of(
                        "lessonId", l.getId(),
                        "title", l.getTitle()
                ))
                .toList();

        return ResponseEntity.ok(result);
    }

    /**
     * GET /api/student/lessons/{lessonId}/study-guide
     * Read-only access to published study guide, glossary, and flashcards for students.
     * Enforces strict review gating: if no published synthesis exists, returns 404.
     */
    @GetMapping("/lessons/{lessonId}/study-guide")
    public ResponseEntity<AiSynthesisResponse> getPublishedStudyGuide(@PathVariable Integer lessonId) {
        Lesson lesson = lessonRepository.findById(lessonId)
                .orElseThrow(() -> new IllegalArgumentException("Lesson not found with id: " + lessonId));

        List<AiLectureSynthesis> publishedList = synthesisRepository.findPublishedByLessonId(lessonId);
        if (publishedList.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        AiLectureSynthesis published = publishedList.get(0);
        AiSynthesisResponse response = orchestrationService.mapToResponse(published, lesson.getTitle());
        return ResponseEntity.ok(response);
    }
}
