package com.olp.repository;

import com.olp.entity.AdaptiveQuizSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface AdaptiveQuizSessionRepository extends JpaRepository<AdaptiveQuizSession, Integer> {
    @Query("SELECT s FROM AdaptiveQuizSession s WHERE s.id = :sessionId AND s.student.id = :studentId")
    Optional<AdaptiveQuizSession> findByIdAndStudentId(@Param("sessionId") Integer sessionId, @Param("studentId") Integer studentId);

    @Query("SELECT s FROM AdaptiveQuizSession s WHERE s.student.id = :studentId AND s.course.id = :courseId ORDER BY s.createdAt DESC")
    List<AdaptiveQuizSession> findByStudentIdAndCourseId(@Param("studentId") Integer studentId, @Param("courseId") Integer courseId);
}