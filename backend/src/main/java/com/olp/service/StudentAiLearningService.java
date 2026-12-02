package com.olp.service;

import com.olp.dto.*;
import com.olp.entity.*;
import com.olp.exception.InvalidCredentialsException;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;


import java.util.*;
import java.util.stream.Collectors;
import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Service providing AI-based learning assistance, content querying, video/material summaries,
 * question explanations, weak topic diagnostics, and personalized resource recommendations
 * (FR-S71, FR-S72, FR-S73, FR-S74, FR-S75, FR-S76, NFR-04, NFR-17).
 */
@Service
public class StudentAiLearningService {

    private final CourseRepository courseRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final LectureRepository lectureRepository;
    private final LectureMaterialRepository lectureMaterialRepository;
    private final QuestionRepository questionRepository;
    private final QuizAttemptAnswerRepository quizAttemptAnswerRepository;
    private final ExamAttemptRepository examAttemptRepository;
    private final AiLearningQueryRepository aiLearningQueryRepository;
    private final LlmOrchestrationService llmOrchestrationService;
    private final LessonRepository lessonRepository;
    private final LectureNotesDocumentRepository notesDocumentRepository;
    private final AiLectureSynthesisRepository synthesisRepository;

    @Autowired(required = false)
    private AiQuotaAndByokService aiQuotaAndByokService;

    @Autowired
    public StudentAiLearningService(CourseRepository courseRepository,
                                    EnrollmentRepository enrollmentRepository,
                                    LectureRepository lectureRepository,
                                    LectureMaterialRepository lectureMaterialRepository,
                                    QuestionRepository questionRepository,
                                    QuizAttemptAnswerRepository quizAttemptAnswerRepository,
                                    ExamAttemptRepository examAttemptRepository,
                                    AiLearningQueryRepository aiLearningQueryRepository,
                                    LlmOrchestrationService llmOrchestrationService,
                                    LessonRepository lessonRepository,
                                    LectureNotesDocumentRepository notesDocumentRepository,
                                    AiLectureSynthesisRepository synthesisRepository) {
        this.courseRepository = courseRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.lectureRepository = lectureRepository;
        this.lectureMaterialRepository = lectureMaterialRepository;
        this.questionRepository = questionRepository;
        this.quizAttemptAnswerRepository = quizAttemptAnswerRepository;
        this.examAttemptRepository = examAttemptRepository;
        this.aiLearningQueryRepository = aiLearningQueryRepository;
        this.llmOrchestrationService = llmOrchestrationService;
        this.lessonRepository = lessonRepository;
        this.notesDocumentRepository = notesDocumentRepository;
        this.synthesisRepository = synthesisRepository;
    }

    public StudentAiLearningService(CourseRepository courseRepository,
                                    EnrollmentRepository enrollmentRepository,
                                    LectureRepository lectureRepository,
                                    LectureMaterialRepository lectureMaterialRepository,
                                    QuestionRepository questionRepository,
                                    QuizAttemptAnswerRepository quizAttemptAnswerRepository,
                                    ExamAttemptRepository examAttemptRepository,
                                    AiLearningQueryRepository aiLearningQueryRepository) {
        this(courseRepository, enrollmentRepository, lectureRepository, lectureMaterialRepository,
             questionRepository, quizAttemptAnswerRepository, examAttemptRepository, aiLearningQueryRepository,
             null, null, null, null);
    }

    @Transactional
    public AiAskResponse askAssistant(User student, AiAskRequest request) {
        if (student == null) {
            throw new InvalidCredentialsException("User is not authenticated");
        }
        if (request == null || request.getCourseId() == null) {
            throw new IllegalArgumentException("Course ID is required");
        }
        if (request.getPrompt() == null || request.getPrompt().trim().isEmpty()) {
            throw new IllegalArgumentException("Prompt cannot be blank");
        }

        Course course = courseRepository.findById(Objects.requireNonNull(request.getCourseId()))
                .orElseThrow(() -> new ResourceNotFoundException("Course not found: " + request.getCourseId()));

        // FR-S72: Permit queries only for enrolled course content (NFR-17)
        if ("student".equalsIgnoreCase(student.getRole())) {
            boolean isEnrolled = enrollmentRepository.existsByStudentIdAndCourseId(student.getId(), course.getId());
            if (!isEnrolled) {
                throw new AccessDeniedException("Access denied: You must be enrolled in this course to query course content");
            }
        }

        String contextTitle = course.getTitle();
        StringBuilder contextBuilder = new StringBuilder();
        if (course.getDescription() != null && !course.getDescription().isBlank()) {
            contextBuilder.append("Course Description: ").append(course.getDescription()).append("\n");
        }
        if (course.getLearningOutcomesList() != null && !course.getLearningOutcomesList().isEmpty()) {
            contextBuilder.append("Learning Outcomes: ").append(String.join("; ", course.getLearningOutcomesList())).append("\n");
        }

        if ("LECTURE".equalsIgnoreCase(request.getContextType()) && request.getContextId() != null) {
            Lecture lecture = lectureRepository.findByIdAndCourseId(request.getContextId(), course.getId()).orElse(null);
            if (lecture != null) {
                contextTitle = lecture.getTitle();
                contextBuilder.append("Lecture: ").append(lecture.getTitle()).append("\n");
                List<LectureMaterial> materials = lectureMaterialRepository.findByLectureIdAndDeletedAtIsNullOrderByOrderIndexAscIdAsc(lecture.getId());
                if (!materials.isEmpty()) {
                    contextBuilder.append("Attached Materials: ");
                    contextBuilder.append(materials.stream().map(LectureMaterial::getTitle).collect(Collectors.joining(", ")));
                    contextBuilder.append("\n");
                }
            }
        } else if ("LESSON".equalsIgnoreCase(request.getContextType()) && request.getContextId() != null) {
            if (lessonRepository != null) {
                Lesson lesson = lessonRepository.findById(request.getContextId()).orElse(null);
                if (lesson != null) {
                    contextTitle = lesson.getTitle();
                    contextBuilder.append("Lesson: ").append(lesson.getTitle()).append("\n");
                    if (lesson.getContent() != null && !lesson.getContent().isBlank()) {
                        contextBuilder.append("Transcript/Content: ").append(lesson.getContent()).append("\n");
                    }
                    if (notesDocumentRepository != null) {
                        List<LectureNotesDocument> notes = notesDocumentRepository.findByLessonIdOrderByCreatedAtDesc(lesson.getId());
                        if (!notes.isEmpty() && notes.get(0).getExtractedText() != null && !notes.get(0).getExtractedText().isBlank()) {
                            contextBuilder.append("Lecture Notes: ").append(notes.get(0).getExtractedText()).append("\n");
                        }
                    }
                    if (synthesisRepository != null) {
                        List<AiLectureSynthesis> syntheses = synthesisRepository.findPublishedByLessonId(lesson.getId());
                        if (!syntheses.isEmpty()) {
                            contextBuilder.append("Synthesis Summary: ").append(syntheses.get(0).getExecutiveSummary()).append("\n");
                        }
                    }
                }
            }
        } else if ("MATERIAL".equalsIgnoreCase(request.getContextType()) && request.getContextId() != null) {
            LectureMaterial material = lectureMaterialRepository.findByIdAndDeletedAtIsNull(request.getContextId()).orElse(null);
            if (material != null && lectureMaterialRepository.existsByIdAndCourseId(material.getId(), course.getId())) {
                contextTitle = material.getTitle();
                contextBuilder.append("Supplementary Material: ").append(material.getTitle())
                        .append(" (Type: ").append(material.getFileType()).append(")\n");
            }
        }

        String contextSnippet = contextBuilder.toString().trim();
        boolean usedByok = authorizeAiCall(student);

        // Generate context-aware educational response via synthesis engine with fallback
        String aiReply = null;
        List<String> followUps = null;
        if (llmOrchestrationService != null) {
            aiReply = llmOrchestrationService.generateAssistantResponse(request.getPrompt().trim(), course.getTitle(), contextTitle, contextSnippet);
            followUps = llmOrchestrationService.generateFollowUps(request.getPrompt().trim(), contextTitle, contextSnippet);
        }
        if (aiReply == null || aiReply.isBlank()) {
            aiReply = generateAiResponse(request.getPrompt().trim(), course.getTitle(), contextTitle, contextSnippet);
        }
        if (followUps == null || followUps.isEmpty()) {
            followUps = generateFollowUps(request.getPrompt().trim(), contextTitle);
        }
        recordAiUsage(student, "CHAT_QUERY", request.getPrompt(), aiReply, usedByok);

        AiLearningQuery log = new AiLearningQuery(
                student, course, "CHAT_QUERY", request.getContextType(),
                request.getContextId(), request.getPrompt().trim(), aiReply
        );
        AiLearningQuery saved = aiLearningQueryRepository.save(log);

        return new AiAskResponse(
                saved.getId(), course.getId(), request.getPrompt().trim(),
                aiReply, contextTitle, followUps, saved.getCreatedAt()
        );
    }

    @Transactional
    public AiSummaryResponse generateSummary(User student, AiSummaryRequest request) {
        if (student == null) {
            throw new InvalidCredentialsException("User is not authenticated");
        }
        if (request == null || request.getCourseId() == null) {
            throw new IllegalArgumentException("Course ID is required");
        }

        Course course = courseRepository.findById(Objects.requireNonNull(request.getCourseId()))
                .orElseThrow(() -> new ResourceNotFoundException("Course not found: " + request.getCourseId()));

        // FR-S73: Permit summary only for permitted course content
        if ("student".equalsIgnoreCase(student.getRole())) {
            boolean isEnrolled = enrollmentRepository.existsByStudentIdAndCourseId(student.getId(), course.getId());
            if (!isEnrolled) {
                throw new AccessDeniedException("Access denied: You must be enrolled to access course materials");
            }
        }

        String sourceType = "COURSE";
        Integer sourceId = course.getId();
        String sourceTitle = course.getTitle();
        StringBuilder contextContent = new StringBuilder();
        if (course.getDescription() != null && !course.getDescription().isBlank()) {
            contextContent.append("Course Description: ").append(course.getDescription()).append("\n");
        }

        if (request.getLectureId() != null) {
            Lecture lecture = lectureRepository.findByIdAndCourseId(request.getLectureId(), course.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Lecture not found: " + request.getLectureId()));
            sourceType = "LECTURE";
            sourceId = lecture.getId();
            sourceTitle = lecture.getTitle();
            contextContent.append("Lecture: ").append(lecture.getTitle()).append("\n");
            List<LectureMaterial> mats = lectureMaterialRepository.findByLectureIdAndDeletedAtIsNullOrderByOrderIndexAscIdAsc(lecture.getId());
            if (!mats.isEmpty()) {
                contextContent.append("Attached Materials: ")
                        .append(mats.stream().map(LectureMaterial::getTitle).collect(Collectors.joining(", ")))
                        .append("\n");
            }
        } else if (request.getMaterialId() != null) {
            LectureMaterial material = lectureMaterialRepository.findByIdAndDeletedAtIsNull(request.getMaterialId())
                    .orElseThrow(() -> new ResourceNotFoundException("Material not found: " + request.getMaterialId()));
            if (!lectureMaterialRepository.existsByIdAndCourseId(material.getId(), course.getId())) {
                throw new AccessDeniedException("Access denied: Material does not belong to this course");
            }
            sourceType = "MATERIAL";
            sourceId = material.getId();
            sourceTitle = material.getTitle();
            contextContent.append("Supplementary Material: ").append(material.getTitle())
                    .append(" (").append(material.getFileType()).append(")\n");
        }

        String snippet = contextContent.toString().trim();
        boolean usedByok = authorizeAiCall(student);
        AiSummaryResponse summaryResponse = null;
        if (llmOrchestrationService != null) {
            summaryResponse = llmOrchestrationService.generateContextualSummary(
                    course.getId(), sourceType, sourceId, sourceTitle, snippet
            );
        }
        if (summaryResponse == null) {
            String summary = "Comprehensive summary for " + sourceTitle + ":\n" +
                    "This module focuses on fundamental concepts and best practices in " + sourceTitle + ". " +
                    "Key themes covered include architectural patterns, syntactic specifications, and practical implementations.";

            List<String> keyTakeaways = List.of(
                    "Grasped core definitions and theoretical foundation of " + sourceTitle,
                    "Understood structural relationships and execution flows",
                    "Reviewed syntax, common pitfalls, and validation mechanisms"
            );

            List<String> suggestedReviewTopics = List.of(
                    sourceTitle + " Fundamentals",
                    "Advanced practical applications",
                    "Self-assessment quiz preparation"
            );
            summaryResponse = new AiSummaryResponse(course.getId(), sourceType, sourceId, sourceTitle, summary, keyTakeaways, suggestedReviewTopics);
        }

        AiLearningQuery log = new AiLearningQuery(
                student, course, "SUMMARY", sourceType, sourceId, "Generate summary for: " + sourceTitle, summaryResponse.getSummary()
        );
        aiLearningQueryRepository.save(log);
        recordAiUsage(student, "SUMMARY", sourceTitle, summaryResponse.getSummary(), usedByok);

        return summaryResponse;
    }

    @Transactional(readOnly = true)
    public QuestionExplanationResponse getQuestionExplanation(User student, Integer questionId, Integer attemptId) {
        if (student == null) {
            throw new InvalidCredentialsException("User is not authenticated");
        }
        if (questionId == null) {
            throw new IllegalArgumentException("Question ID is required");
        }
        Question question = questionRepository.findByIdWithDetails(questionId)
                .orElseThrow(() -> new ResourceNotFoundException("Question not found: " + questionId));

        if (attemptId != null) {
            ExamAttempt attempt = examAttemptRepository.findById(Objects.requireNonNull(attemptId)).orElse(null);
            if (attempt != null && (attempt.getStudent() == null || !student.getId().equals(attempt.getStudent().getId()))) {
                throw new AccessDeniedException("Access denied to attempt questions");
            }
        }

        // FR-S74: Provide explanation for assessment questions
        String correctAnswer = question.getCorrectAnswer() != null ? question.getCorrectAnswer() : "See rubric";
        String topic = question.getTopic() != null ? question.getTopic() : "General";

        QuestionExplanationResponse response = new QuestionExplanationResponse();
        response.setQuestionId(question.getId());
        response.setQuestionText(question.getQuestionText());
        response.setQuestionType(question.getQuestionType() != null ? question.getQuestionType().name() : "MULTIPLE_CHOICE");
        response.setTopic(topic);
        response.setCorrectAnswer(correctAnswer);
        response.setExplanation("The correct answer is '" + correctAnswer + "'. In this concept, the underlying rule requires adherence to standard specifications and correct semantics.");
        response.setKeyConcept("Key Concept: Understanding " + topic + " and evaluating required assertions systematically.");
        response.setStepByStepSolution(List.of(
                "Step 1: Analyze question prompt and identify key constraints.",
                "Step 2: Eliminate options that violate structural rules.",
                "Step 3: Confirm that '" + correctAnswer + "' fully satisfies the criteria."
        ));
        response.setRecommendedStudyTopic("Review module: " + topic);

        return response;
    }

    @Transactional(readOnly = true)
    public WeakTopicsResponse identifyWeakTopics(User student, Integer courseId) {
        if (student == null) {
            throw new InvalidCredentialsException("User is not authenticated");
        }
        Course course = courseRepository.findById(Objects.requireNonNull(courseId))
                .orElseThrow(() -> new ResourceNotFoundException("Course not found: " + courseId));

        List<QuizAttemptAnswer> answers = quizAttemptAnswerRepository.findStudentAnswersByCourse(student.getId(), courseId);

        Map<String, int[]> topicStats = new LinkedHashMap<>(); // topic -> [total, correct]

        for (QuizAttemptAnswer ans : answers) {
            Question q = ans.getQuestion();
            String topic = (q != null && q.getTopic() != null && !q.getTopic().trim().isEmpty())
                    ? q.getTopic().trim() : "General";

            topicStats.putIfAbsent(topic, new int[]{0, 0});
            int[] stats = topicStats.get(topic);
            stats[0]++; // total

            if (ans.getEvaluationStatus() == EvaluationStatus.CORRECT ||
                    (ans.getAwardedMarks() != null && ans.getAwardedMarks().doubleValue() > 0)) {
                stats[1]++; // correct
            }
        }

        List<TopicAccuracyDto> breakdown = new ArrayList<>();
        List<String> weakTopics = new ArrayList<>();
        int totalQuestions = 0;
        int totalCorrect = 0;

        for (Map.Entry<String, int[]> entry : topicStats.entrySet()) {
            String topic = entry.getKey();
            int total = entry.getValue()[0];
            int correct = entry.getValue()[1];
            double accuracy = total > 0 ? (correct * 100.0) / total : 0.0;

            String status = accuracy >= 80.0 ? "STRONG" : (accuracy >= 60.0 ? "MODERATE" : "WEAK");
            if ("WEAK".equals(status)) {
                weakTopics.add(topic);
            }

            totalQuestions += total;
            totalCorrect += correct;

            breakdown.add(new TopicAccuracyDto(topic, total, correct, Math.round(accuracy * 10.0) / 10.0, status));
        }

        double overallAccuracy = totalQuestions > 0 ? (totalCorrect * 100.0) / totalQuestions : 0.0;

        String feedbackSummary;
        if (weakTopics.isEmpty()) {
            if (totalQuestions == 0) {
                feedbackSummary = "No submitted assessment attempts yet for course '" + course.getTitle() + "'. Complete quizzes to unlock weak-topic analysis.";
            } else {
                feedbackSummary = "Great job! You have demonstrated strong competency across all evaluated topics in this course.";
            }
        } else {
            feedbackSummary = "Identified " + weakTopics.size() + " topic(s) needing additional practice: "
                    + String.join(", ", weakTopics) + ". Review recommended materials and practice questions below.";
        }

        WeakTopicsResponse response = new WeakTopicsResponse();
        response.setCourseId(course.getId());
        response.setOverallAccuracy(Math.round(overallAccuracy * 10.0) / 10.0);
        response.setTotalQuestionsEvaluated(totalQuestions);
        response.setTopicBreakdown(breakdown);
        response.setWeakTopics(weakTopics);
        response.setFeedbackSummary(feedbackSummary);

        return response;
    }

    @Transactional(readOnly = true)
    public ResourceRecommendationResponse recommendLearningResources(User student, Integer courseId) {
        if (student == null) {
            throw new InvalidCredentialsException("User is not authenticated");
        }
        Course course = courseRepository.findById(Objects.requireNonNull(courseId))
                .orElseThrow(() -> new ResourceNotFoundException("Course not found: " + courseId));

        WeakTopicsResponse weakTopicsRes = identifyWeakTopics(student, courseId);
        List<String> weakTopics = weakTopicsRes.getWeakTopics();

        List<ResourceRecommendationResponse.RecommendedItemDto> recLectures = new ArrayList<>();
        List<ResourceRecommendationResponse.RecommendedItemDto> recMaterials = new ArrayList<>();
        List<ResourceRecommendationResponse.RecommendedItemDto> recQuestions = new ArrayList<>();

        List<Lecture> allLectures = lectureRepository.findByCourseIdOrderByOrderIndexAsc(courseId);
        for (Lecture lec : allLectures) {
            if (lec == null || lec.getTitle() == null) {
                continue;
            }
            boolean matches = weakTopics.isEmpty() || weakTopics.stream().anyMatch(t ->
                    lec.getTitle().toLowerCase().contains(t.toLowerCase()));

            if (matches && recLectures.size() < 3) {
                recLectures.add(new ResourceRecommendationResponse.RecommendedItemDto(
                        lec.getId(), lec.getTitle(), "VIDEO_LECTURE",
                        weakTopics.isEmpty() ? "General" : weakTopics.get(0), "BEGINNER",
                        "/courses/" + courseId + "/lectures/" + lec.getId()
                ));
            }
        }

        List<LectureMaterial> materials = lectureMaterialRepository.findActiveMaterialsByCourseId(courseId);
        for (LectureMaterial mat : materials) {
            if (mat == null || mat.getTitle() == null) {
                continue;
            }
            boolean matches = weakTopics.isEmpty() || weakTopics.stream().anyMatch(t ->
                    mat.getTitle().toLowerCase().contains(t.toLowerCase()));

            if (matches && recMaterials.size() < 3) {
                recMaterials.add(new ResourceRecommendationResponse.RecommendedItemDto(
                        mat.getId(), mat.getTitle(), "READING_MATERIAL",
                        weakTopics.isEmpty() ? "General" : weakTopics.get(0), "INTERMEDIATE",
                        mat.getFileUrl()
                ));
            }
        }
        if (recMaterials.size() < 3) {
            for (LectureMaterial mat : materials) {
                if (mat == null || mat.getTitle() == null) {
                    continue;
                }
                boolean alreadyAdded = recMaterials.stream().anyMatch(r -> r.getId().equals(mat.getId()));
                if (!alreadyAdded && recMaterials.size() < 3) {
                    recMaterials.add(new ResourceRecommendationResponse.RecommendedItemDto(
                            mat.getId(), mat.getTitle(), "READING_MATERIAL",
                            weakTopics.isEmpty() ? "General" : weakTopics.get(0), "INTERMEDIATE",
                            mat.getFileUrl()
                    ));
                }
            }
        }

        for (String topic : weakTopics) {
            List<Question> questions = questionRepository.findByCourseIdAndTopicAndDifficulty(courseId, topic, null);
            for (Question q : questions) {
                if (recQuestions.size() < 5) {
                    recQuestions.add(new ResourceRecommendationResponse.RecommendedItemDto(
                            q.getId(), q.getQuestionText(), "PRACTICE_QUESTION",
                            topic, q.getDifficulty() != null ? q.getDifficulty() : "MEDIUM", null
                    ));
                }
            }
        }

        ResourceRecommendationResponse response = new ResourceRecommendationResponse();
        response.setCourseId(course.getId());
        response.setTargetedWeakTopics(weakTopics);
        response.setRecommendedLectures(recLectures);
        response.setRecommendedMaterials(recMaterials);
        response.setRecommendedPracticeQuestions(recQuestions);
        response.setRationale("Recommendations generated based on your assessment performance, prioritizing weak topics.");

        return response;
    }

    private String generateAiResponse(String prompt, String courseTitle, String contextTitle, String contextSnippet) {
        return "In " + courseTitle + " (" + contextTitle + "):\n\n" +
                "Regarding your question: \"" + prompt + "\"\n\n" +
                "Core Concept:\n" +
                "Based on the course syllabus, " + contextTitle + " establishes essential patterns. " +
                "When implementing solutions in this domain, ensure that all syntax is valid, proper scoping is applied, and edge cases are handled.\n\n" +
                "Key Rules to Follow:\n" +
                "1. Confirm adherence to standard specifications and syntax.\n" +
                "2. Maintain separation of concerns across modules.\n" +
                "3. Validate inputs and handle edge conditions gracefully.\n\n" +
                "Next Steps:\n" +
                "You can practice applying this concept in the course exercises or review the corresponding lecture notes.";
    }

    private List<String> generateFollowUps(String prompt, String contextTitle) {
        return List.of(
                "Can you provide a code example for " + contextTitle + "?",
                "What are the most common mistakes beginners make in " + contextTitle + "?",
                "How is this topic tested on the course quizzes?"
        );
    }

    @Transactional
    public RagAskResponse askAssistantWithPdf(
            User student,
            Integer courseId,
            String question,
            Integer lectureId,
            Integer lessonId,
            MultipartFile file) {

        if (student == null) {
            throw new InvalidCredentialsException("User is not authenticated");
        }
        if (courseId == null) {
            throw new IllegalArgumentException("Course ID is required");
        }
        if (question == null || question.trim().isEmpty()) {
            throw new IllegalArgumentException("Question cannot be blank");
        }

        Course course = courseRepository.findById(Objects.requireNonNull(courseId))
                .orElseThrow(() -> new ResourceNotFoundException("Course not found: " + courseId));

        if ("student".equalsIgnoreCase(student.getRole())) {
            boolean isEnrolled = enrollmentRepository.existsByStudentIdAndCourseId(student.getId(), course.getId());
            if (!isEnrolled) {
                throw new AccessDeniedException("Access denied: You must be enrolled in this course to query course content");
            }
        }

        byte[] pdfBytes = null;
        String pdfFilename = null;
        if (file != null && !file.isEmpty()) {
            pdfFilename = file.getOriginalFilename();
            try {
                pdfBytes = file.getBytes();
            } catch (IOException e) {
                throw new IllegalArgumentException("Failed to read uploaded file: " + e.getMessage());
            }
        }

        String videoId = null;
        String contextTitle = course.getTitle();
        String transcriptText = null;
        String contextType = "COURSE";
        Integer contextId = course.getId();

        if (lectureId != null) {
            Lecture lecture = lectureRepository.findByIdAndCourseId(lectureId, course.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Lecture not found in course: " + lectureId));
            contextType = "LECTURE";
            contextId = lecture.getId();
            contextTitle = lecture.getTitle();
            videoId = resolveVideoId(lecture.getVideoId(), lecture.getYoutubeUrl());
        } else if (lessonId != null && lessonRepository != null) {
            Lesson lesson = lessonRepository.findById(lessonId)
                    .orElseThrow(() -> new ResourceNotFoundException("Lesson not found: " + lessonId));
            contextType = "LESSON";
            contextId = lesson.getId();
            contextTitle = lesson.getTitle();
            transcriptText = lesson.getContent();
            videoId = resolveVideoId(null, lesson.getContentUrl());
        } else {
            List<Lecture> courseLectures = lectureRepository.findByCourseIdOrderByOrderIndexAsc(course.getId());
            if (courseLectures != null && !courseLectures.isEmpty()) {
                Lecture firstLecture = courseLectures.get(0);
                contextTitle = firstLecture.getTitle();
                videoId = resolveVideoId(firstLecture.getVideoId(), firstLecture.getYoutubeUrl());
            }
        }

        boolean usedByok = authorizeAiCall(student);
        RagAskResponse ragResponse;
        if (llmOrchestrationService != null) {
            ragResponse = llmOrchestrationService.askWithPdfRag(
                    question.trim(), pdfBytes, pdfFilename, videoId, contextTitle, course.getTitle(), transcriptText
            );
        } else {
            ragResponse = new RagAskResponse();
            ragResponse.setQuestion(question.trim());
            ragResponse.setContextTitle(contextTitle);
            ragResponse.setAnswer(generateAiResponse(question.trim(), course.getTitle(), contextTitle,
                    transcriptText != null ? transcriptText : ""));
            ragResponse.setMode("DETERMINISTIC_FALLBACK");
        }

        List<String> followUps = (llmOrchestrationService != null)
                ? llmOrchestrationService.generateFollowUps(question.trim(), contextTitle, transcriptText)
                : generateFollowUps(question.trim(), contextTitle);
        recordAiUsage(student, "RAG_QA", question, ragResponse.getAnswer(), usedByok);

        AiLearningQuery logEntry = new AiLearningQuery(
                student, course, "RAG_PDF_QUERY", contextType,
                contextId, question.trim(), ragResponse.getAnswer()
        );
        AiLearningQuery saved = aiLearningQueryRepository.save(logEntry);

        ragResponse.setQueryId(saved.getId());
        ragResponse.setCourseId(course.getId());
        ragResponse.setSuggestedFollowUps(followUps);
        ragResponse.setCreatedAt(saved.getCreatedAt());
        return ragResponse;
    }

    private String resolveVideoId(String videoId, String url) {
        if (videoId != null && !videoId.isBlank()) {
            return videoId.trim();
        }
        if (url == null || url.isBlank()) {
            return null;
        }
        Matcher matcher = Pattern.compile("(?:v=|youtu\\.be/|embed/)([A-Za-z0-9_-]{11})").matcher(url);
        return matcher.find() ? matcher.group(1) : null;
    }

    private boolean authorizeAiCall(User student) {
        if (aiQuotaAndByokService == null || student == null || student.getId() == null) {
            return false;
        }
        return aiQuotaAndByokService.authorizeAndResolveByok(student, "gemini").isPresent();
    }

    private void recordAiUsage(User student, String feature, String promptText, String responseText, boolean usedByok) {
        if (aiQuotaAndByokService == null || student == null || student.getId() == null) {
            return;
        }
        int promptTokens = promptText != null ? Math.max(1, promptText.length() / 4) : 0;
        int completionTokens = responseText != null ? Math.max(1, responseText.length() / 4) : 0;
        aiQuotaAndByokService.recordUsage(student.getId(), feature, "gemini", promptTokens, completionTokens, usedByok);
    }
}
