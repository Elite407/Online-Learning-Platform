package com.olp.repository;

import com.olp.entity.Subtopic;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface SubtopicRepository extends JpaRepository<Subtopic, Integer> {
    @Query("SELECT s FROM Subtopic s WHERE s.course.id = :courseId ORDER BY s.id ASC")
    List<Subtopic> findByCourseId(@Param("courseId") Integer courseId);

    @Query("SELECT s FROM Subtopic s WHERE s.course.id = :courseId AND s.slug = :slug")
    Optional<Subtopic> findByCourseIdAndSlug(@Param("courseId") Integer courseId, @Param("slug") String slug);
}