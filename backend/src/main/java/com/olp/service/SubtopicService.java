package com.olp.service;

import com.olp.dto.QuestionSubtopicAssignmentRequest;
import com.olp.dto.SubtopicRequest;
import com.olp.entity.*;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

@Service
public class SubtopicService {

    private final SubtopicRepository subtopicRepository;
    private final QuestionSubtopicRepository questionSubtopicRepository;
    private final QuestionRepository questionRepository;
    private final CourseRepository courseRepository;
    private final StudentSubtopicMasteryRepository masteryRepository;
    private LlmOrchestrationService llmOrchestrationService;

    public SubtopicService(
            SubtopicRepository subtopicRepository,
            QuestionSubtopicRepository questionSubtopicRepository,
            QuestionRepository questionRepository,
            CourseRepository courseRepository,
            StudentSubtopicMasteryRepository masteryRepository) {
        this.subtopicRepository = subtopicRepository;
        this.questionSubtopicRepository = questionSubtopicRepository;
        this.questionRepository = questionRepository;
        this.courseRepository = courseRepository;
        this.masteryRepository = masteryRepository;
    }

    @Autowired(required = false)
    public void setLlmOrchestrationService(LlmOrchestrationService llmOrchestrationService) {
        this.llmOrchestrationService = llmOrchestrationService;
    }

    @Transactional(readOnly = true)
    public List<Subtopic> getCourseSubtopics(Integer courseId) {
        return subtopicRepository.findByCourseId(courseId);
    }

    @Transactional
    public Subtopic createSubtopic(Integer courseId, SubtopicRequest req) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found: " + courseId));
        Subtopic parent = req.getParentId() != null
                ? subtopicRepository.findById(req.getParentId()).orElse(null) : null;
        String slug = (req.getSlug() != null && !req.getSlug().isBlank())
                ? req.getSlug().trim().toLowerCase()
                : req.getName().trim().toLowerCase().replaceAll("[^a-z0-9]+", "-");
        return subtopicRepository.save(new Subtopic(course, parent, req.getName().trim(), slug));
    }

    @Transactional
    public List<QuestionSubtopic> assignQuestionSubtopics(Integer questionId, QuestionSubtopicAssignmentRequest req) {
        Question question = questionRepository.findById(questionId)
                .orElseThrow(() -> new ResourceNotFoundException("Question not found: " + questionId));
        List<QuestionSubtopic> existing = questionSubtopicRepository.findByQuestionIdWithSubtopic(questionId);
        questionSubtopicRepository.deleteAll(existing);

        List<QuestionSubtopic> saved = new ArrayList<>();
        for (QuestionSubtopicAssignmentRequest.TagWeightItem item : req.getTags()) {
            Subtopic sub = subtopicRepository.findById(item.getSubtopicId())
                    .orElseThrow(() -> new ResourceNotFoundException("Subtopic not found: " + item.getSubtopicId()));
            saved.add(questionSubtopicRepository.save(
                    new QuestionSubtopic(question, sub, item.getWeight(), item.getSource())));
        }
        return saved;
    }

    @Transactional
    public int backfillFromLegacyTags(Integer courseId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found: " + courseId));
        List<Question> questions = questionRepository.findByCourseIdOrderByCreatedAtDesc(courseId);
        int linked = 0;
        for (Question q : questions) {
            if (!questionSubtopicRepository.findByQuestionIdWithSubtopic(q.getId()).isEmpty()) continue;
            Set<String> names = new LinkedHashSet<>();
            if (q.getTopic() != null && !q.getTopic().isBlank()) names.add(q.getTopic().trim());
            if (q.getTags() != null && !q.getTags().isBlank()) {
                for (String t : q.getTags().split(",")) {
                    if (!t.isBlank()) names.add(t.trim());
                }
            }
            for (String rawName : names) {
                String slug = rawName.toLowerCase().replaceAll("[^a-z0-9]+", "-");
                Subtopic sub = subtopicRepository.findByCourseIdAndSlug(courseId, slug)
                        .orElseGet(() -> subtopicRepository.save(new Subtopic(course, null, rawName, slug)));
                questionSubtopicRepository.save(new QuestionSubtopic(q, sub, BigDecimal.ONE, "MANUAL"));
                linked++;
            }
        }
        return linked;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> suggestAutoTagsForQuestion(Integer courseId, Integer questionId) {
        Question question = questionRepository.findById(questionId)
                .orElseThrow(() -> new ResourceNotFoundException("Question not found: " + questionId));
        List<String> availableNames = subtopicRepository.findByCourseId(courseId)
                .stream().map(Subtopic::getName).toList();
        if (llmOrchestrationService != null) {
            return llmOrchestrationService.suggestSubtopicTags(question.getQuestionText(), availableNames);
        }
        return List.of();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getCourseMasteryHeatmap(Integer courseId) {
        List<Subtopic> subtopics = subtopicRepository.findByCourseId(courseId);
        List<Map<String, Object>> heatmap = new ArrayList<>();
        for (Subtopic s : subtopics) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("subtopicId", s.getId());
            row.put("name", s.getName());
            row.put("slug", s.getSlug());
            heatmap.add(row);
        }
        return heatmap;
    }
}
