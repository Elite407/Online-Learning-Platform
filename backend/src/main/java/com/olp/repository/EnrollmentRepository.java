package com.olp.repository;

import com.olp.dto.MyCourseResponse;
import com.olp.entity.Enrollment;
import com.olp.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Integer> {

    /**
     * One query, no N+1: selects only the fields the dashboard needs.
     * Most recently enrolled courses come first.
     */
    @Query("SELECT new com.olp.dto.MyCourseResponse(c.id, c.title, i.name, e.enrolledAt) " +
           "FROM Enrollment e " +
           "JOIN e.course c " +
           "JOIN c.instructor i " +
           "WHERE e.student.id = :studentId " +
           "AND c.status <> com.olp.entity.CourseStatus.DRAFT " +
           "ORDER BY e.enrolledAt DESC")
    List<MyCourseResponse> findMyCourses(@Param("studentId") Integer studentId);

    @Query("SELECT e FROM Enrollment e JOIN FETCH e.course WHERE e.student.id = :studentId")
    List<Enrollment> findByStudentId(@Param("studentId") Integer studentId);

    @Query("SELECT e FROM Enrollment e JOIN FETCH e.student WHERE e.course.id = :courseId")
    List<Enrollment> findByCourseId(@Param("courseId") Integer courseId);

    @Query("SELECT CASE WHEN COUNT(e) > 0 THEN true ELSE false END FROM Enrollment e WHERE e.student.id = :studentId AND e.course.id = :courseId")
    boolean existsByStudentIdAndCourseId(@Param("studentId") Integer studentId, @Param("courseId") Integer courseId);

    @Query("SELECT e FROM Enrollment e WHERE e.student.id = :studentId AND e.course.id = :courseId")
    Optional<Enrollment> findByStudentIdAndCourseId(@Param("studentId") Integer studentId, @Param("courseId") Integer courseId);

    @Modifying
    @Query("DELETE FROM Enrollment e WHERE e.student.id = :studentId AND e.course.id = :courseId")
    void deleteByStudentIdAndCourseId(@Param("studentId") Integer studentId, @Param("courseId") Integer courseId);

    @Query("SELECT COUNT(e) FROM Enrollment e WHERE e.course.id = :courseId")
    long countByCourseId(@Param("courseId") Integer courseId);

    @Query("SELECT e.course.id, COUNT(e) FROM Enrollment e WHERE e.course.id IN :courseIds GROUP BY e.course.id")
    List<Object[]> countEnrollmentsByCourseIds(@Param("courseIds") List<Integer> courseIds);

    @Query("SELECT e.course.id FROM Enrollment e WHERE e.student.id = :studentId AND e.course.id IN :courseIds")
    Set<Integer> findEnrolledCourseIds(@Param("studentId") Integer studentId, @Param("courseIds") Collection<Integer> courseIds);

    @Query("SELECT e.student FROM Enrollment e WHERE e.course.id = :courseId ORDER BY e.enrolledAt ASC")
    List<User> findEnrolledStudentsByCourseId(@Param("courseId") Integer courseId);

    @Query("SELECT e FROM Enrollment e JOIN FETCH e.student s WHERE e.course.id = :courseId ORDER BY e.enrolledAt ASC")
    List<Enrollment> findByCourseIdWithStudent(@Param("courseId") Integer courseId);

    @Query("SELECT e FROM Enrollment e JOIN FETCH e.student s WHERE e.course.id = :courseId AND e.enrolledAt >= :startDate AND e.enrolledAt <= :endDate ORDER BY e.enrolledAt ASC")
    List<Enrollment> findByCourseIdAndEnrolledAtBetweenWithStudent(
            @Param("courseId") Integer courseId,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate);

    @Query("SELECT e.course.instructor.id, COUNT(e) FROM Enrollment e " +
           "WHERE e.course.instructor IS NOT NULL GROUP BY e.course.instructor.id")
    List<Object[]> countEnrollmentsByInstructor();
}
