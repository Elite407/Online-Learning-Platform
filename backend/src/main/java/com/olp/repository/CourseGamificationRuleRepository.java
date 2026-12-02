package com.olp.repository;

import com.olp.entity.CourseGamificationRule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CourseGamificationRuleRepository extends JpaRepository<CourseGamificationRule, Integer> {

    @Query("SELECT r FROM CourseGamificationRule r JOIN FETCH r.course LEFT JOIN FETCH r.updatedBy WHERE r.course.id = :courseId")
    Optional<CourseGamificationRule> findByCourseId(@Param("courseId") Integer courseId);

    @Query("SELECT r FROM CourseGamificationRule r JOIN FETCH r.course WHERE r.course.id IN :courseIds")
    List<CourseGamificationRule> findByCourseIdIn(@Param("courseIds") Collection<Integer> courseIds);
}
