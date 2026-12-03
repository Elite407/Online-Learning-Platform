package com.olp.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.olp.dto.AiQuestionDraftDto;
import com.olp.dto.AiQuestionReviewDecisionResponse;
import com.olp.dto.AiQuestionReviewRequest;
import com.olp.dto.AiQuestionSuggestionRequest;
import com.olp.dto.AiQuestionSuggestionResponse;
import com.olp.entity.Course;
import com.olp.entity.Lecture;
import com.olp.entity.LectureNotesDocument;
import com.olp.entity.Lesson;
import com.olp.entity.Question;
import com.olp.entity.QuestionType;
import com.olp.entity.Quiz;
import com.olp.entity.QuizQuestion;
import com.olp.entity.User;
import com.olp.exception.InvalidCredentialsException;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.CourseInstructorRepository;
import com.olp.repository.CourseRepository;
import com.olp.repository.LectureNotesDocumentRepository;
import com.olp.repository.LectureRepository;
import com.olp.repository.LessonRepository;
import com.olp.repository.QuestionRepository;
import com.olp.repository.QuizQuestionRepository;
import com.olp.repository.QuizRepository;
import com.olp.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Steps 67 & 68 (FR-I53 & FR-I55):
 * - Generates UNSAVED AI quiz question suggestions grounded in a selected Lesson or Lecture.
 * - Enforces a human-in-the-loop review gate (EDIT / ACCEPT / REJECT) before persisting anything
 *   into `questions` or `quiz_questions`, always tagging accepted items with origin = "AI_GENERATED".
 */
@Service
public class InstructorAiSuggestionService {

    public static final int DEFAULT_SUGGESTION_COUNT = 5;
    public static final int MAX_SUGGESTION_COUNT = 20;
    private static final Set<String> SUPPORTED_TYPES = Set.of(
            "MULTIPLE_CHOICE",
            "MULTIPLE_SELECT",
            "TRUE_FALSE",
            "NUMERICAL",
            "DESCRIPTIVE"
    );

    private final InstructorAiProvider aiProvider;
    private final CourseRepository courseRepository;
    private final CourseInstructorRepository courseInstructorRepository;
    private final LessonRepository lessonRepository;
    private final LectureRepository lectureRepository;
    private final LectureNotesDocumentRepository notesDocumentRepository;
    private final QuestionRepository questionRepository;
    private final QuizRepository quizRepository;
    private final QuizQuestionRepository quizQuestionRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;

    /**
     * In-memory staging store for UNSAVED FR-I53 drafts so nothing touches student-facing DB tables
     * until explicit instructor approval via FR-I55.
     */
    private final Map<String, StagedDraft> stagedDrafts = new ConcurrentHashMap<>();

    public InstructorAiSuggestionService(
            InstructorAiProvider aiProvider,
            CourseRepository courseRepository,
            CourseInstructorRepository courseInstructorRepository,
            LessonRepository lessonRepository,
            LectureRepository lectureRepository,
            LectureNotesDocumentRepository notesDocumentRepository,
            QuestionRepository questionRepository,
            QuizRepository quizRepository,
            QuizQuestionRepository quizQuestionRepository,
            UserRepository userRepository,
            ObjectMapper objectMapper) {
        this.aiProvider = aiProvider;
        this.courseRepository = courseRepository;
        this.courseInstructorRepository = courseInstructorRepository;
        this.lessonRepository = lessonRepository;
        this.lectureRepository = lectureRepository;
        this.notesDocumentRepository = notesDocumentRepository;
        this.questionRepository = questionRepository;
        this.quizRepository = quizRepository;
        this.quizQuestionRepository = quizQuestionRepository;
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
    }

    public User resolveUser(Authentication authentication) {
        if (authentication == null || authentication.getPrincipal() == null) {
            throw new InvalidCredentialsException("User is not authenticated");
        }
        if (authentication.getPrincipal() instanceof User user) {
            return user;
        }
        return userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new InvalidCredentialsException("User not found"));
    }

    /**
     * Step 67 / FR-I53: Generates N unsaved draft questions for a course Lesson or Lecture.
     * Guaranteed NOT to insert into `questions` or `quiz_questions`.
     */
    @Transactional(readOnly = true)
    public AiQuestionSuggestionResponse suggestQuestions(
            User currentUser,
            Integer courseId,
            AiQuestionSuggestionRequest request) {

        Course course = validateAndResolveCourseAccess(currentUser, courseId);
        AiQuestionSuggestionRequest req = request != null ? request : new AiQuestionSuggestionRequest();

        int safeCount = req.getCount() == null
                ? DEFAULT_SUGGESTION_COUNT
                : Math.max(1, Math.min(MAX_SUGGESTION_COUNT, req.getCount()));
        List<String> normalizedTypes = normalizeQuestionTypes(req.getQuestionTypes());
        String difficulty = normalizeDifficulty(req.getDifficulty());

        Lesson lesson = null;
        Lecture lecture = null;
        String sourceTitle = course.getTitle();
        String videoId = null;
        StringBuilder contextBuilder = new StringBuilder();

        if (req.getLessonId() != null) {
            lesson = lessonRepository.findById(req.getLessonId())
                    .orElseThrow(() -> new ResourceNotFoundException("Lesson not found with id: " + req.getLessonId()));
            Integer lessonCourseId = resolveLessonCourseId(lesson);
            if (lessonCourseId != null && !lessonCourseId.equals(course.getId())) {
                throw new IllegalArgumentException("Lesson " + req.getLessonId() + " does not belong to course " + course.getId());
            }
            sourceTitle = lesson.getTitle();
            if (lesson.getContent() != null && !lesson.getContent().isBlank()) {
                contextBuilder.append(lesson.getContent().trim()).append("\n\n");
            }
            List<LectureNotesDocument> docs = notesDocumentRepository.findByLessonIdOrderByCreatedAtDesc(lesson.getId());
            if (docs != null) {
                for (LectureNotesDocument doc : docs) {
                    if (doc != null && doc.getExtractedText() != null && !doc.getExtractedText().isBlank()) {
                        contextBuilder.append(doc.getExtractedText().trim()).append("\n\n");
                    }
                }
            }
        }

        if (req.getLectureId() != null) {
            lecture = lectureRepository.findById(req.getLectureId())
                    .orElseThrow(() -> new ResourceNotFoundException("Lecture not found with id: " + req.getLectureId()));
            if (lecture.getCourseId() != null && !lecture.getCourseId().equals(course.getId())) {
                throw new IllegalArgumentException("Lecture " + req.getLectureId() + " does not belong to course " + course.getId());
            }
            sourceTitle = lecture.getTitle();
            videoId = lecture.getVideoId();
        }

        if (req.getTranscriptText() != null && !req.getTranscriptText().isBlank()) {
            contextBuilder.append(req.getTranscriptText().trim()).append("\n\n");
        }
        if (req.getNotesText() != null && !req.getNotesText().isBlank()) {
            contextBuilder.append(req.getNotesText().trim()).append("\n\n");
        }

        InstructorAiProvider.QuestionSuggestionCommand command = new InstructorAiProvider.QuestionSuggestionCommand(
                contextBuilder.toString().trim(),
                videoId,
                sourceTitle,
                safeCount,
                normalizedTypes,
                difficulty
        );

        InstructorAiProvider.QuestionSuggestionResult result = aiProvider.suggestQuizQuestions(command);
        String sessionId = UUID.randomUUID().toString();
        String topic = (req.getTopic() != null && !req.getTopic().isBlank()) ? req.getTopic().trim() : sourceTitle;

        List<AiQuestionDraftDto> stagedList = new ArrayList<>();
        List<AiQuestionDraftDto> providerDrafts = result != null && result.drafts() != null ? result.drafts() : List.of();
        for (AiQuestionDraftDto rawDraft : providerDrafts) {
            AiQuestionDraftDto draft = copyDraft(rawDraft);
            String draftId = UUID.randomUUID().toString();
            draft.setDraftId(draftId);
            draft.setCourseId(course.getId());
            draft.setLessonId(lesson != null ? lesson.getId() : null);
            draft.setLectureId(lecture != null ? lecture.getId() : null);
            draft.setTopic(draft.getTopic() != null && !draft.getTopic().isBlank() ? draft.getTopic() : topic);
            draft.setOrigin("AI_GENERATED");
            draft.setReviewStatus("DRAFT");
            if (draft.getDefaultMarks() == null) {
                draft.setDefaultMarks(BigDecimal.ONE);
            }
            if (draft.getNegativeMarks() == null) {
                draft.setNegativeMarks(BigDecimal.ZERO);
            }
            stagedDrafts.put(draftId, new StagedDraft(course.getId(), currentUser.getId(), draft));
            stagedList.add(copyDraft(draft));
        }

        AiQuestionSuggestionResponse response = new AiQuestionSuggestionResponse();
        response.setSessionId(sessionId);
        response.setCourseId(course.getId());
        response.setLessonId(lesson != null ? lesson.getId() : null);
        response.setLectureId(lecture != null ? lecture.getId() : null);
        response.setSourceTitle(sourceTitle);
        response.setLabel("AI-generated");
        response.setMode(result != null ? result.mode() : "UNKNOWN");
        response.setDegraded(result != null && result.degraded());
        response.setNotice(result != null ? result.notice() : null);
        response.setGeneratedAt(LocalDateTime.now());
        response.setDrafts(stagedList);
        return response;
    }

    /**
     * Retrieves a staged unsaved draft for instructor review.
     */
    @Transactional(readOnly = true)
    public AiQuestionDraftDto getDraft(User currentUser, String draftId) {
        StagedDraft staged = requireStagedDraft(currentUser, draftId);
        return copyDraft(staged.draft());
    }

    /**
     * Step 68 / FR-I55: Human-in-the-loop review gate for an AI-suggested question draft.
     * Supports EDIT (updates draft without persisting), REJECT (discards without persisting),
     * and ACCEPT (persists to Question Bank OR target Quiz with origin = "AI_GENERATED").
     */
    @Transactional
    public AiQuestionReviewDecisionResponse reviewDraft(
            User currentUser,
            String draftId,
            AiQuestionReviewRequest request) {

        if (request == null || request.getDecision() == null || request.getDecision().isBlank()) {
            throw new IllegalArgumentException("Review decision is required (EDIT, ACCEPT, or REJECT)");
        }

        StagedDraft staged = requireStagedDraft(currentUser, draftId);
        AiQuestionDraftDto draft = staged.draft();
        String decision = request.getDecision().trim().toUpperCase();

        applyEdits(draft, request);

        if ("EDIT".equals(decision)) {
            if (!"DRAFT".equals(draft.getReviewStatus())) {
                throw new IllegalStateException("Only DRAFT suggestions can be edited");
            }
            draft.setOrigin("AI_GENERATED");
            draft.setReviewStatus("DRAFT");
            return buildDecisionResponse(draft, false, null, null, null, null, draft.getOrigin(), null, "Draft updated. Not yet saved to course bank or quiz.");
        }

        if ("REJECT".equals(decision)) {
            draft.setReviewStatus("REJECTED");
            return buildDecisionResponse(draft, false, null, null, null, null, draft.getOrigin(), null, "Draft rejected and withheld from student-facing assessments.");
        }

        if (!"ACCEPT".equals(decision)) {
            throw new IllegalArgumentException("Invalid review decision: " + decision + ". Allowed: EDIT, ACCEPT, REJECT");
        }

        if ("ACCEPTED".equals(draft.getReviewStatus()) && draft.getSavedQuestionId() != null) {
            throw new IllegalStateException("Draft " + draftId + " has already been accepted and persisted");
        }
        if ("REJECTED".equals(draft.getReviewStatus())) {
            throw new IllegalStateException("Rejected draft " + draftId + " cannot be accepted");
        }
        if (draft.getQuestionText() == null || draft.getQuestionText().isBlank()) {
            throw new IllegalArgumentException("Question text cannot be blank when accepting a draft");
        }

        Course course = validateAndResolveCourseAccess(currentUser, staged.courseId());
        String targetType = resolveTargetType(request);
        boolean saveToBank = "QUESTION_BANK".equals(targetType);

        Quiz targetQuiz = null;
        if ("QUIZ".equals(targetType)) {
            if (request.getQuizId() == null) {
                throw new IllegalArgumentException("quizId is required when targetType is QUIZ");
            }
            targetQuiz = quizRepository.findById(request.getQuizId())
                    .orElseThrow(() -> new ResourceNotFoundException("Quiz not found with id: " + request.getQuizId()));
            if (targetQuiz.getCourse() != null && !targetQuiz.getCourse().getId().equals(course.getId())) {
                throw new IllegalArgumentException("Quiz " + request.getQuizId() + " does not belong to course " + course.getId());
            }
        }

        Question question = new Question();
        question.setCourse(course);
        question.setCreatedBy(currentUser);
        question.setQuestionText(draft.getQuestionText().trim());
        QuestionType parsedType = QuestionType.fromString(draft.getQuestionType());
        question.setQuestionType(parsedType);
        question.setOptionsJson(serializeOptions(draft.getOptions()));
        question.setCorrectAnswer(draft.getCorrectAnswer());
        question.setDefaultMarks(draft.getDefaultMarks() != null ? draft.getDefaultMarks() : BigDecimal.ONE);
        question.setNegativeMarks(draft.getNegativeMarks() != null ? draft.getNegativeMarks() : BigDecimal.ZERO);
        question.setNumericalTolerance(draft.getNumericalTolerance() != null ? draft.getNumericalTolerance() : BigDecimal.ZERO);
        question.setGradingRubric(draft.getGradingRubric());
        question.setRequiresManualGrading(parsedType == QuestionType.DESCRIPTIVE);
        question.setExplanation(draft.getExplanation());
        question.setTopic(draft.getTopic());
        question.setDifficulty(draft.getDifficulty());
        question.setOrigin("AI_GENERATED");
        question.setIsBankQuestion(saveToBank);

        Question savedQuestion = questionRepository.save(question);
        Integer savedQuizQuestionId = null;

        if (targetQuiz != null) {
            int nextOrder = quizQuestionRepository.findMaxOrderIndexByQuizId(targetQuiz.getId()) + 1;
            QuizQuestion qq = new QuizQuestion(
                    targetQuiz,
                    savedQuestion,
                    nextOrder,
                    savedQuestion.getDefaultMarks(),
                    savedQuestion.getNegativeMarks(),
                    Boolean.TRUE
            );
            QuizQuestion savedQq = quizQuestionRepository.save(qq);
            savedQuizQuestionId = savedQq.getId();
        }

        draft.setReviewStatus("ACCEPTED");
        draft.setOrigin("AI_GENERATED");
        draft.setSavedQuestionId(savedQuestion.getId());
        draft.setSavedQuizQuestionId(savedQuizQuestionId);

        String message = saveToBank
                ? "Accepted AI-generated question and saved to course Question Bank."
                : "Accepted AI-generated question and added to quiz #" + targetQuiz.getId() + ".";

        return buildDecisionResponse(
                draft,
                true,
                targetType,
                savedQuestion.getId(),
                targetQuiz != null ? targetQuiz.getId() : null,
                savedQuizQuestionId,
                savedQuestion.getOrigin(),
                savedQuestion.getIsBankQuestion(),
                message
        );
    }

    private StagedDraft requireStagedDraft(User currentUser, String draftId) {
        if (draftId == null || draftId.isBlank()) {
            throw new IllegalArgumentException("draftId is required");
        }
        StagedDraft staged = stagedDrafts.get(draftId.trim());
        if (staged == null) {
            throw new ResourceNotFoundException("AI question draft not found: " + draftId);
        }
        validateAndResolveCourseAccess(currentUser, staged.courseId());
        return staged;
    }

    private Course validateAndResolveCourseAccess(User currentUser, Integer courseId) {
        if (currentUser == null || currentUser.getId() == null) {
            throw new InvalidCredentialsException("User is not authenticated");
        }
        if (courseId == null) {
            throw new IllegalArgumentException("Course ID is required");
        }
        boolean isAdmin = "admin".equalsIgnoreCase(currentUser.getRole());
        boolean isInstructor = "instructor".equalsIgnoreCase(currentUser.getRole());
        if (!isAdmin && !isInstructor) {
            throw new AccessDeniedException("Access denied: only instructors or admins can use the AI Copilot");
        }
        if (!isAdmin && !"active".equalsIgnoreCase(currentUser.getAccountStatus())) {
            throw new AccessDeniedException("Access denied: instructor account is not active");
        }

        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with id: " + courseId));
        if (course.isDeleted()) {
            throw new ResourceNotFoundException("Course not found with id: " + courseId);
        }

        boolean isOwner = course.getInstructor() != null && currentUser.getId().equals(course.getInstructor().getId());
        boolean isCoInstructor = courseInstructorRepository.existsByCourseIdAndInstructorId(courseId, currentUser.getId());
        if (!isAdmin && !isOwner && !isCoInstructor) {
            throw new AccessDeniedException("Access denied: you are not an instructor for course " + courseId);
        }
        return course;
    }

    private static Integer resolveLessonCourseId(Lesson lesson) {
        if (lesson != null && lesson.getSection() != null
                && lesson.getSection().getModule() != null
                && lesson.getSection().getModule().getCourse() != null) {
            return lesson.getSection().getModule().getCourse().getId();
        }
        return null;
    }

    private static List<String> normalizeQuestionTypes(List<String> requested) {
        Set<String> valid = new LinkedHashSet<>();
        if (requested != null) {
            for (String raw : requested) {
                if (raw == null || raw.isBlank()) {
                    continue;
                }
                String upper = raw.trim().toUpperCase();
                if (!SUPPORTED_TYPES.contains(upper)) {
                    throw new IllegalArgumentException(
                            "Unsupported FR-I21 question type: " + raw
                                    + ". Allowed: MULTIPLE_CHOICE, MULTIPLE_SELECT, TRUE_FALSE, NUMERICAL, DESCRIPTIVE");
                }
                valid.add(upper);
            }
        }
        if (valid.isEmpty()) {
            valid.add("MULTIPLE_CHOICE");
        }
        return new ArrayList<>(valid);
    }

    private static String normalizeDifficulty(String difficulty) {
        if (difficulty == null || difficulty.isBlank()) {
            return "MEDIUM";
        }
        String upper = difficulty.trim().toUpperCase();
        if ("EASY".equals(upper) || "MEDIUM".equals(upper) || "HARD".equals(upper)) {
            return upper;
        }
        return "MEDIUM";
    }

    private static String resolveTargetType(AiQuestionReviewRequest request) {
        if (request.getTargetType() != null && !request.getTargetType().isBlank()) {
            String normalized = request.getTargetType().trim().toUpperCase();
            if ("QUESTION_BANK".equals(normalized) || "BANK".equals(normalized)) {
                return "QUESTION_BANK";
            }
            if ("QUIZ".equals(normalized)) {
                return "QUIZ";
            }
            throw new IllegalArgumentException("Invalid targetType: " + request.getTargetType() + ". Allowed: QUESTION_BANK, QUIZ");
        }
        return request.getQuizId() != null ? "QUIZ" : "QUESTION_BANK";
    }

    private static void applyEdits(AiQuestionDraftDto draft, AiQuestionReviewRequest request) {
        if (request.getQuestionText() != null) {
            draft.setQuestionText(request.getQuestionText());
        }
        if (request.getQuestionType() != null && !request.getQuestionType().isBlank()) {
            String upper = request.getQuestionType().trim().toUpperCase();
            if (!SUPPORTED_TYPES.contains(upper)) {
                throw new IllegalArgumentException("Unsupported FR-I21 question type: " + request.getQuestionType());
            }
            draft.setQuestionType(upper);
        }
        if (request.getOptions() != null) {
            draft.setOptions(request.getOptions());
        }
        if (request.getCorrectAnswer() != null) {
            draft.setCorrectAnswer(request.getCorrectAnswer());
        }
        if (request.getNumericalTolerance() != null) {
            draft.setNumericalTolerance(request.getNumericalTolerance());
        }
        if (request.getGradingRubric() != null) {
            draft.setGradingRubric(request.getGradingRubric());
        }
        if (request.getExplanation() != null) {
            draft.setExplanation(request.getExplanation());
        }
        if (request.getDifficulty() != null && !request.getDifficulty().isBlank()) {
            draft.setDifficulty(normalizeDifficulty(request.getDifficulty()));
        }
        if (request.getTopic() != null) {
            draft.setTopic(request.getTopic());
        }
        if (request.getDefaultMarks() != null) {
            draft.setDefaultMarks(request.getDefaultMarks());
        }
        if (request.getNegativeMarks() != null) {
            draft.setNegativeMarks(request.getNegativeMarks());
        }
        if (request.getReviewerNotes() != null) {
            draft.setReviewerNotes(request.getReviewerNotes());
        }
    }

    private String serializeOptions(List<String> options) {
        if (options == null || options.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(options);
        } catch (Exception ex) {
            return null;
        }
    }

    private static AiQuestionReviewDecisionResponse buildDecisionResponse(
            AiQuestionDraftDto draft,
            boolean persisted,
            String targetType,
            Integer questionId,
            Integer quizId,
            Integer quizQuestionId,
            String origin,
            Boolean isBankQuestion,
            String message) {
        AiQuestionReviewDecisionResponse res = new AiQuestionReviewDecisionResponse();
        res.setDraftId(draft.getDraftId());
        res.setReviewStatus(draft.getReviewStatus());
        res.setPersisted(persisted);
        res.setTargetType(targetType);
        res.setQuestionId(questionId);
        res.setQuizId(quizId);
        res.setQuizQuestionId(quizQuestionId);
        res.setOrigin(origin != null ? origin : draft.getOrigin());
        res.setIsBankQuestion(isBankQuestion);
        res.setDraft(copyDraft(draft));
        res.setMessage(message);
        return res;
    }

    private static AiQuestionDraftDto copyDraft(AiQuestionDraftDto src) {
        AiQuestionDraftDto copy = new AiQuestionDraftDto();
        copy.setDraftId(src.getDraftId());
        copy.setCourseId(src.getCourseId());
        copy.setLessonId(src.getLessonId());
        copy.setLectureId(src.getLectureId());
        copy.setQuestionText(src.getQuestionText());
        copy.setQuestionType(src.getQuestionType());
        copy.setOptions(src.getOptions());
        copy.setCorrectAnswer(src.getCorrectAnswer());
        copy.setNumericalTolerance(src.getNumericalTolerance());
        copy.setGradingRubric(src.getGradingRubric());
        copy.setExplanation(src.getExplanation());
        copy.setDifficulty(src.getDifficulty());
        copy.setTopic(src.getTopic());
        copy.setDefaultMarks(src.getDefaultMarks());
        copy.setNegativeMarks(src.getNegativeMarks());
        copy.setOrigin(src.getOrigin());
        copy.setReviewStatus(src.getReviewStatus());
        copy.setReviewerNotes(src.getReviewerNotes());
        copy.setSavedQuestionId(src.getSavedQuestionId());
        copy.setSavedQuizQuestionId(src.getSavedQuizQuestionId());
        return copy;
    }

    private record StagedDraft(Integer courseId, Integer creatorId, AiQuestionDraftDto draft) {
    }
}
