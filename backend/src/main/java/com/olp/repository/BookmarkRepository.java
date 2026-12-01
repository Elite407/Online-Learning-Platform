package com.olp.repository;

import com.olp.entity.Bookmark;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Optional;
import java.util.Set;

@Repository
public interface BookmarkRepository extends JpaRepository<Bookmark, Integer> {

    boolean existsByStudentIdAndCourseId(Integer studentId, Integer courseId);

    Optional<Bookmark> findByStudentIdAndCourseId(Integer studentId, Integer courseId);

    void deleteByStudentIdAndCourseId(Integer studentId, Integer courseId);

    @Query("SELECT b.courseId FROM Bookmark b WHERE b.studentId = :studentId AND b.courseId IN :courseIds")
    Set<Integer> findBookmarkedCourseIds(@Param("studentId") Integer studentId, @Param("courseIds") Collection<Integer> courseIds);
}