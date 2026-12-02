package com.olp.repository;

import com.olp.entity.ExamAttemptAnswer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ExamAttemptAnswerRepository extends JpaRepository<ExamAttemptAnswer, Integer> {

    @Query("SELECT a FROM ExamAttemptAnswer a WHERE a.attempt.id = :attemptId AND a.question.id = :questionId")
    Optional<ExamAttemptAnswer> findAnswer(@Param("attemptId") Integer attemptId, @Param("questionId") Integer questionId);

    @Query("SELECT a FROM ExamAttemptAnswer a JOIN FETCH a.question WHERE a.attempt.id = :attemptId ORDER BY a.question.id")
    List<ExamAttemptAnswer> findAnswers(@Param("attemptId") Integer attemptId);

    @Query("SELECT a FROM ExamAttemptAnswer a " +
           "JOIN FETCH a.question q " +
           "JOIN FETCH a.attempt att " +
           "JOIN FETCH att.exam ex " +
           "WHERE ex.course.id = :courseId " +
           "AND UPPER(att.status) IN ('SUBMITTED', 'AUTO_SUBMITTED', 'GRADED', 'EVALUATED') " +
           "AND (:examId IS NULL OR ex.id = :examId) " +
           "AND (:publishedOnly = false OR att.isPublished = true OR ex.resultsPublished = true) " +
           "AND (CAST(:startDate AS timestamp) IS NULL OR att.submittedAt >= :startDate) " +
           "AND (CAST(:endDate AS timestamp) IS NULL OR att.submittedAt <= :endDate)")
    List<ExamAttemptAnswer> findSubmittedAnswersForAnalytics(
            @Param("courseId") Integer courseId,
            @Param("examId") Integer examId,
            @Param("publishedOnly") boolean publishedOnly,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate);
}
