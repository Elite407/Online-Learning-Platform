package com.olp.repository;

import com.olp.entity.StudentLeaderboardPreference;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface StudentLeaderboardPreferenceRepository extends JpaRepository<StudentLeaderboardPreference, Integer> {

    @Query("SELECT p FROM StudentLeaderboardPreference p JOIN FETCH p.student WHERE p.student.id = :studentId AND p.course IS NULL")
    Optional<StudentLeaderboardPreference> findGlobalByStudentId(@Param("studentId") Integer studentId);

    @Query("SELECT p FROM StudentLeaderboardPreference p JOIN FETCH p.student WHERE p.student.id = :studentId AND p.course.id = :courseId")
    Optional<StudentLeaderboardPreference> findByStudentIdAndCourseId(
            @Param("studentId") Integer studentId,
            @Param("courseId") Integer courseId);

    @Query("SELECT p FROM StudentLeaderboardPreference p JOIN FETCH p.student WHERE p.student.id IN :studentIds AND (p.course IS NULL OR p.course.id = :courseId)")
    List<StudentLeaderboardPreference> findForStudentsAndCourse(
            @Param("studentIds") Collection<Integer> studentIds,
            @Param("courseId") Integer courseId);

    @Query("SELECT p FROM StudentLeaderboardPreference p JOIN FETCH p.student WHERE p.student.id IN :studentIds AND p.course IS NULL")
    List<StudentLeaderboardPreference> findGlobalForStudents(@Param("studentIds") Collection<Integer> studentIds);
}
