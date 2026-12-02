package com.olp.repository;

import com.olp.entity.Review;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ReviewRepository extends JpaRepository<Review, Integer> {

    List<Review> findByCourseIdOrderByCreatedAtDesc(Integer courseId);

    boolean existsByCourseIdAndStudentId(Integer courseId, Integer studentId);

    Optional<Review> findByCourseIdAndStudentId(Integer courseId, Integer studentId);

    @Query("SELECT AVG(r.rating) FROM Review r WHERE r.courseId = :courseId")
    Double findAverageRatingByCourseId(@Param("courseId") Integer courseId);

    @Query("SELECT COUNT(r) FROM Review r WHERE r.courseId = :courseId")
    long countByCourseId(@Param("courseId") Integer courseId);

    @Query("SELECT r.courseId, COUNT(r), AVG(r.rating) FROM Review r WHERE r.courseId IN :courseIds GROUP BY r.courseId")
    List<Object[]> findReviewStatsByCourseIds(@Param("courseIds") Collection<Integer> courseIds);

    @Query("SELECT c.instructor.id, AVG(r.rating), COUNT(r) FROM Review r " +
           "JOIN Course c ON r.courseId = c.id " +
           "WHERE c.instructor IS NOT NULL GROUP BY c.instructor.id")
    List<Object[]> summarizeRatingsByInstructor();
}