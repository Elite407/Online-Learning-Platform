package com.olp.service;

import com.olp.dto.CourseDiscussionRequest;
import com.olp.dto.CourseDiscussionResponse;
import com.olp.dto.DiscussionQuestionRequest;
import com.olp.dto.DiscussionReplyRequest;
import com.olp.dto.DiscussionReplyResponse;
import com.olp.dto.DiscussionThreadResponse;
import com.olp.dto.NotificationPayload;
import com.olp.entity.Course;
import com.olp.entity.CourseDiscussion;
import com.olp.entity.CourseDiscussionReply;
import com.olp.entity.CourseStatus;
import com.olp.entity.DiscussionReply;
import com.olp.entity.Lecture;
import com.olp.entity.User;
import com.olp.exception.InvalidCredentialsException;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.CourseDiscussionReplyRepository;
import com.olp.repository.CourseDiscussionRepository;
import com.olp.repository.CourseInstructorRepository;
import com.olp.repository.CourseRepository;
import com.olp.repository.DiscussionReplyRepository;
import com.olp.repository.EnrollmentRepository;
import com.olp.repository.LectureRepository;
import com.olp.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Step 29 / FR-I40 & FR-S63/S64: Course Q&A Discussions Service.
 * Supports student discussions, question posting, instructor/student reply threads,
 * upvoting, unanswered filtering, pinning, marking answered, and notifying students
 * when an instructor replies.
 */
@Service
public class CourseDiscussionService {

    public static final String NOTIFICATION_TYPE_DISCUSSION_REPLY = "DISCUSSION_REPLY";
    public static final String NOTIFICATION_TYPE_DISCUSSION_QUESTION = "DISCUSSION_QUESTION";

    private final CourseDiscussionRepository discussionRepository;
    private final DiscussionReplyRepository replyRepository;
    private final CourseDiscussionReplyRepository courseDiscussionReplyRepository;
    private final CourseRepository courseRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final LectureRepository lectureRepository;
    private final CourseInstructorRepository courseInstructorRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;

    @Autowired(required = false)
    private StudentNotificationService studentNotificationService;

    public CourseDiscussionService(
            CourseDiscussionRepository discussionRepository,
            DiscussionReplyRepository replyRepository,
            CourseDiscussionReplyRepository courseDiscussionReplyRepository,
            CourseRepository courseRepository,
            EnrollmentRepository enrollmentRepository,
            LectureRepository lectureRepository,
            CourseInstructorRepository courseInstructorRepository,
            UserRepository userRepository,
            NotificationService notificationService) {
        this.discussionRepository = discussionRepository;
        this.replyRepository = replyRepository;
        this.courseDiscussionReplyRepository = courseDiscussionReplyRepository;
        this.courseRepository = courseRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.lectureRepository = lectureRepository;
        this.courseInstructorRepository = courseInstructorRepository;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
    }

    public void setStudentNotificationService(StudentNotificationService studentNotificationService) {
        this.studentNotificationService = studentNotificationService;
    }

    // =========================================================================
    // FR-S63 / FR-S64: Student Discussion API Methods
    // =========================================================================

    @Transactional(readOnly = true)
    public List<CourseDiscussionResponse> getDiscussions(User user, Integer courseId, String category) {
        if (user == null) {
            throw new InvalidCredentialsException("User is not authenticated");
        }
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found: " + courseId));

        if ("student".equalsIgnoreCase(user.getRole())) {
            boolean enrolled = enrollmentRepository.existsByStudentIdAndCourseId(user.getId(), courseId);
            if (!enrolled && course.getStatus() != CourseStatus.PUBLISHED) {
                throw new AccessDeniedException("You must be enrolled in this course to view discussions");
            }
        }

        List<CourseDiscussion> discussions;
        if (category != null && !category.trim().isEmpty() && !"ALL".equalsIgnoreCase(category)) {
            discussions = discussionRepository.findByCourseIdAndCategory(courseId, category.toUpperCase().trim());
        } else {
            discussions = discussionRepository.findByCourseIdOrderByCreatedAtDesc(courseId);
        }

        return discussions.stream().map(d -> {
            int replyCount = replyRepository.countByDiscussionId(d.getId());
            return CourseDiscussionResponse.fromEntity(d, replyCount);
        }).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getDiscussionDetails(User user, Integer discussionId) {
        if (user == null) {
            throw new InvalidCredentialsException("User is not authenticated");
        }
        CourseDiscussion discussion = discussionRepository.findById(discussionId)
                .orElseThrow(() -> new ResourceNotFoundException("Discussion thread not found: " + discussionId));

        List<DiscussionReply> replies = replyRepository.findByDiscussionIdOrderByCreatedAtAsc(discussionId);
        List<DiscussionReplyResponse> replyDtos = replies.stream()
                .map(DiscussionReplyResponse::fromEntity)
                .collect(Collectors.toList());

        CourseDiscussionResponse headerDto = CourseDiscussionResponse.fromEntity(discussion, replies.size());

        Map<String, Object> result = new HashMap<>();
        result.put("discussion", headerDto);
        result.put("replies", replyDtos);
        return result;
    }

    @Transactional
    public CourseDiscussionResponse createDiscussion(User student, Integer courseId, CourseDiscussionRequest request) {
        if (student == null) {
            throw new InvalidCredentialsException("User is not authenticated");
        }
        if (request == null || request.getTitle() == null || request.getTitle().trim().isEmpty()) {
            throw new IllegalArgumentException("Title cannot be blank");
        }
        if (request.getContent() == null || request.getContent().trim().isEmpty()) {
            throw new IllegalArgumentException("Content cannot be blank");
        }

        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found: " + courseId));

        if ("student".equalsIgnoreCase(student.getRole())) {
            boolean enrolled = enrollmentRepository.existsByStudentIdAndCourseId(student.getId(), courseId);
            if (!enrolled) {
                throw new AccessDeniedException("You must be enrolled in this course to start a discussion or ask a question");
            }
        }

        Lecture lecture = null;
        if (request.getLectureId() != null) {
            lecture = lectureRepository.findById(request.getLectureId()).orElse(null);
        }

        CourseDiscussion discussion = new CourseDiscussion(
                course, student, request.getTitle().trim(), request.getContent().trim(),
                request.getCategory(), lecture
        );
        CourseDiscussion saved = discussionRepository.save(discussion);
        return CourseDiscussionResponse.fromEntity(saved, 0);
    }

    @Transactional
    public DiscussionReplyResponse replyToDiscussion(User user, Integer discussionId, DiscussionReplyRequest request) {
        if (user == null) {
            throw new InvalidCredentialsException("User is not authenticated");
        }
        if (request == null || request.getContent() == null || request.getContent().trim().isEmpty()) {
            throw new IllegalArgumentException("Reply content cannot be blank");
        }

        CourseDiscussion discussion = discussionRepository.findById(discussionId)
                .orElseThrow(() -> new ResourceNotFoundException("Discussion thread not found: " + discussionId));

        Course course = discussion.getCourse();
        boolean isInstructor = "instructor".equalsIgnoreCase(user.getRole()) ||
                (courseInstructorRepository != null && courseInstructorRepository.existsByCourseIdAndInstructorId(course.getId(), user.getId())) ||
                (course.getInstructor() != null && user.getId().equals(course.getInstructor().getId()));

        if ("student".equalsIgnoreCase(user.getRole())) {
            boolean enrolled = enrollmentRepository.existsByStudentIdAndCourseId(user.getId(), course.getId());
            if (!enrolled) {
                throw new AccessDeniedException("You must be enrolled in this course to reply in discussions");
            }
        }

        DiscussionReply reply = new DiscussionReply(
                discussion, user, request.getContent().trim(), isInstructor, false
        );
        DiscussionReply saved = replyRepository.save(reply);

        if (isInstructor) {
            discussion.setIsAnswered(true);
            discussionRepository.save(discussion);

            // Notify the student who asked the question (FR-S64, FR-S65)
            if (studentNotificationService != null && !user.getId().equals(discussion.getStudent().getId())) {
                studentNotificationService.createNotification(
                        discussion.getStudent(), course, "DISCUSSION_REPLY",
                        "Instructor replied to your question: " + discussion.getTitle(),
                        saved.getContent(), discussion.getId(), "/courses/" + course.getId() + "/discussions/" + discussion.getId()
                );
            }
        }

        return DiscussionReplyResponse.fromEntity(saved);
    }

    @Transactional
    public CourseDiscussionResponse upvoteDiscussion(User user, Integer discussionId) {
        if (user == null) {
            throw new InvalidCredentialsException("User is not authenticated");
        }
        CourseDiscussion discussion = discussionRepository.findById(discussionId)
                .orElseThrow(() -> new ResourceNotFoundException("Discussion thread not found: " + discussionId));

        discussion.setUpvotes((discussion.getUpvotes() != null ? discussion.getUpvotes() : 0) + 1);
        CourseDiscussion saved = discussionRepository.save(discussion);
        int replyCount = replyRepository.countByDiscussionId(discussionId);
        return CourseDiscussionResponse.fromEntity(saved, replyCount);
    }

    // =========================================================================
    // Step 29 / FR-I40: Instructor & Course Q&A Discussion Thread Methods
    // =========================================================================

    /**
     * FR-I40: List student questions for a course (all or unanswered only) for the instructor.
     */
    @Transactional(readOnly = true)
    public List<DiscussionThreadResponse> getInstructorCourseDiscussions(
            Integer instructorId,
            Integer courseId,
            boolean unansweredOnly) {
        verifyInstructorCourseAccess(instructorId, courseId);
        List<CourseDiscussion> discussions = unansweredOnly
                ? discussionRepository.findUnansweredByCourseIdOrdered(courseId)
                : discussionRepository.findByCourseIdOrdered(courseId);
        return attachReplies(discussions);
    }

    /**
     * FR-S63/S64: List course discussions for students/public viewers (optionally filtered by unanswered or lectureId).
     */
    @Transactional(readOnly = true)
    public List<DiscussionThreadResponse> getCourseDiscussions(
            Integer courseId,
            boolean unansweredOnly,
            Integer lectureId) {
        if (!courseRepository.existsById(courseId)) {
            throw new ResourceNotFoundException("Course not found with ID: " + courseId);
        }
        List<CourseDiscussion> discussions = unansweredOnly
                ? discussionRepository.findUnansweredByCourseIdOrdered(courseId)
                : discussionRepository.findByCourseIdOrdered(courseId);

        if (lectureId != null) {
            discussions = discussions.stream()
                    .filter(d -> d.getLecture() != null && lectureId.equals(d.getLecture().getId()))
                    .collect(Collectors.toList());
        }
        return attachReplies(discussions);
    }

    /**
     * FR-S63: Student (or instructor) posts a new question in the course Q&A forum.
     */
    @Transactional
    public DiscussionThreadResponse createQuestion(
            Integer userId,
            Integer courseId,
            DiscussionQuestionRequest request) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with ID: " + courseId));
        User author = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + userId));

        boolean isInstructor = isCourseInstructorOrAdmin(course, author);
        boolean isEnrolled = enrollmentRepository.existsByStudentIdAndCourseId(userId, courseId);
        if (!isInstructor && !isEnrolled) {
            throw new AccessDeniedException("Only enrolled students or course instructors can post questions");
        }

        if (request == null || request.getTitle() == null || request.getTitle().isBlank()) {
            throw new IllegalArgumentException("Question title is required");
        }
        if (request.getContent() == null || request.getContent().isBlank()) {
            throw new IllegalArgumentException("Question content is required");
        }

        Lecture lecture = null;
        if (request.getLectureId() != null) {
            lecture = lectureRepository.findById(request.getLectureId())
                    .orElseThrow(() -> new ResourceNotFoundException("Lecture not found with ID: " + request.getLectureId()));
        }

        CourseDiscussion discussion = new CourseDiscussion(
                course,
                lecture,
                author,
                request.getTitle().trim(),
                request.getContent().trim()
        );
        CourseDiscussion saved = discussionRepository.save(discussion);

        if (notificationService != null && course.getInstructor() != null
                && !course.getInstructor().getId().equals(author.getId())) {
            NotificationPayload payload = new NotificationPayload(
                    "New Q&A Question in " + course.getTitle() + ": " + saved.getTitle(),
                    author.getName() + " asked: " + saved.getContent(),
                    "/courses/" + courseId
            )
                    .withMetadata("courseId", courseId)
                    .withMetadata("discussionId", saved.getId())
                    .withMetadata("studentName", author.getName());
            notificationService.notify(course.getInstructor(), NOTIFICATION_TYPE_DISCUSSION_QUESTION, payload);
        }

        return DiscussionThreadResponse.fromEntity(saved, Collections.emptyList());
    }

    /**
     * FR-I40: Instructor replies to a student question, optionally marks thread answered, and notifies the student.
     */
    @Transactional
    public DiscussionThreadResponse replyAsInstructor(
            Integer instructorId,
            Integer courseId,
            Integer discussionId,
            DiscussionReplyRequest request) {
        Course course = verifyInstructorCourseAccess(instructorId, courseId);
        User instructor = userRepository.findById(instructorId)
                .orElseThrow(() -> new ResourceNotFoundException("Instructor not found with ID: " + instructorId));
        CourseDiscussion discussion = discussionRepository.findByIdAndCourseId(discussionId, courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Discussion question not found with ID: " + discussionId));

        if (request == null || request.getContent() == null || request.getContent().isBlank()) {
            throw new IllegalArgumentException("Reply content is required");
        }

        boolean official = request.getOfficialAnswer() == null || request.getOfficialAnswer();
        CourseDiscussionReply reply = new CourseDiscussionReply(
                discussion,
                instructor,
                "instructor",
                request.getContent().trim(),
                official
        );
        courseDiscussionReplyRepository.save(reply);

        boolean shouldMarkAnswered = request.getMarkAsAnswered() == null || request.getMarkAsAnswered();
        if (shouldMarkAnswered && !discussion.isAnswered()) {
            discussion.setAnswered(true);
            discussionRepository.save(discussion);
        }

        User questionAuthor = discussion.getAuthor();
        if (notificationService != null && questionAuthor != null && questionAuthor.getId() != null
                && !questionAuthor.getId().equals(instructorId)) {
            NotificationPayload payload = new NotificationPayload(
                    "Instructor Replied to Your Question in " + course.getTitle(),
                    instructor.getName() + " replied to \"" + discussion.getTitle() + "\": " + reply.getContent(),
                    "/courses/" + courseId
            )
                    .withMetadata("courseId", courseId)
                    .withMetadata("courseTitle", course.getTitle())
                    .withMetadata("discussionId", discussion.getId())
                    .withMetadata("instructorName", instructor.getName());
            notificationService.notify(questionAuthor, NOTIFICATION_TYPE_DISCUSSION_REPLY, payload);
        }

        List<DiscussionReplyResponse> replies = courseDiscussionReplyRepository.findByDiscussionIdOrdered(discussionId)
                .stream()
                .map(DiscussionReplyResponse::fromEntity)
                .collect(Collectors.toList());
        return DiscussionThreadResponse.fromEntity(discussion, replies);
    }

    /**
     * FR-S64: Student or instructor posts a reply in an existing thread.
     */
    @Transactional
    public DiscussionThreadResponse addReply(
            Integer userId,
            Integer courseId,
            Integer discussionId,
            DiscussionReplyRequest request) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with ID: " + courseId));
        User replier = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + userId));
        CourseDiscussion discussion = discussionRepository.findByIdAndCourseId(discussionId, courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Discussion question not found with ID: " + discussionId));

        boolean isInstructor = isCourseInstructorOrAdmin(course, replier);
        if (isInstructor) {
            return replyAsInstructor(userId, courseId, discussionId, request);
        }

        boolean isEnrolled = enrollmentRepository.existsByStudentIdAndCourseId(userId, courseId);
        if (!isEnrolled) {
            throw new AccessDeniedException("Only enrolled students or course instructors can reply to discussions");
        }

        if (request == null || request.getContent() == null || request.getContent().isBlank()) {
            throw new IllegalArgumentException("Reply content is required");
        }

        CourseDiscussionReply reply = new CourseDiscussionReply(
                discussion,
                replier,
                "student",
                request.getContent().trim(),
                false
        );
        courseDiscussionReplyRepository.save(reply);

        List<DiscussionReplyResponse> replies = courseDiscussionReplyRepository.findByDiscussionIdOrdered(discussionId)
                .stream()
                .map(DiscussionReplyResponse::fromEntity)
                .collect(Collectors.toList());
        return DiscussionThreadResponse.fromEntity(discussion, replies);
    }

    /**
     * FR-I40: Mark a discussion question as answered or unanswered.
     */
    @Transactional
    public DiscussionThreadResponse setAnsweredStatus(
            Integer instructorId,
            Integer courseId,
            Integer discussionId,
            Boolean answered) {
        verifyInstructorCourseAccess(instructorId, courseId);
        CourseDiscussion discussion = discussionRepository.findByIdAndCourseId(discussionId, courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Discussion question not found with ID: " + discussionId));

        boolean nextAnswered = answered != null ? answered : !discussion.isAnswered();
        discussion.setAnswered(nextAnswered);
        CourseDiscussion saved = discussionRepository.save(discussion);

        List<DiscussionReplyResponse> replies = courseDiscussionReplyRepository.findByDiscussionIdOrdered(discussionId)
                .stream()
                .map(DiscussionReplyResponse::fromEntity)
                .collect(Collectors.toList());
        return DiscussionThreadResponse.fromEntity(saved, replies);
    }

    /**
     * FR-I40: Pin or unpin a discussion question at the top of the course Q&A forum.
     */
    @Transactional
    public DiscussionThreadResponse setPinnedStatus(
            Integer instructorId,
            Integer courseId,
            Integer discussionId,
            Boolean pinned) {
        verifyInstructorCourseAccess(instructorId, courseId);
        CourseDiscussion discussion = discussionRepository.findByIdAndCourseId(discussionId, courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Discussion question not found with ID: " + discussionId));

        boolean nextPinned = pinned != null ? pinned : !discussion.isPinned();
        discussion.setPinned(nextPinned);
        CourseDiscussion saved = discussionRepository.save(discussion);

        List<DiscussionReplyResponse> replies = courseDiscussionReplyRepository.findByDiscussionIdOrdered(discussionId)
                .stream()
                .map(DiscussionReplyResponse::fromEntity)
                .collect(Collectors.toList());
        return DiscussionThreadResponse.fromEntity(saved, replies);
    }

    /**
     * FR-I40: Delete a discussion thread from the course Q&A forum.
     */
    @Transactional
    public void deleteDiscussion(Integer instructorId, Integer courseId, Integer discussionId) {
        verifyInstructorCourseAccess(instructorId, courseId);
        CourseDiscussion discussion = discussionRepository.findByIdAndCourseId(discussionId, courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Discussion question not found with ID: " + discussionId));
        discussionRepository.delete(discussion);
    }

    private List<DiscussionThreadResponse> attachReplies(List<CourseDiscussion> discussions) {
        if (discussions == null || discussions.isEmpty()) {
            return Collections.emptyList();
        }
        List<Integer> ids = discussions.stream().map(CourseDiscussion::getId).collect(Collectors.toList());
        List<CourseDiscussionReply> allReplies = courseDiscussionReplyRepository.findByDiscussionIdsOrdered(ids);

        Map<Integer, List<DiscussionReplyResponse>> repliesByDiscussion = new HashMap<>();
        for (CourseDiscussionReply reply : allReplies) {
            Integer discId = reply.getDiscussion().getId();
            repliesByDiscussion.computeIfAbsent(discId, k -> new ArrayList<>())
                    .add(DiscussionReplyResponse.fromEntity(reply));
        }

        return discussions.stream()
                .map(d -> DiscussionThreadResponse.fromEntity(
                        d,
                        repliesByDiscussion.getOrDefault(d.getId(), Collections.emptyList())))
                .collect(Collectors.toList());
    }

    private Course verifyInstructorCourseAccess(Integer userId, Integer courseId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with ID: " + courseId));

        boolean isOwner = course.getInstructor() != null && course.getInstructor().getId().equals(userId);
        boolean isCoInstructor = courseInstructorRepository.existsByCourseIdAndInstructorId(courseId, userId);

        if (!isOwner && !isCoInstructor) {
            throw new AccessDeniedException("You do not have permission to manage Q&A discussions for this course");
        }
        return course;
    }

    private boolean isCourseInstructorOrAdmin(Course course, User user) {
        if (user == null || user.getId() == null) {
            return false;
        }
        if ("admin".equalsIgnoreCase(user.getRole())) {
            return true;
        }
        boolean isOwner = course.getInstructor() != null && course.getInstructor().getId().equals(user.getId());
        boolean isCoInstructor = courseInstructorRepository.existsByCourseIdAndInstructorId(course.getId(), user.getId());
        return isOwner || isCoInstructor;
    }
}
