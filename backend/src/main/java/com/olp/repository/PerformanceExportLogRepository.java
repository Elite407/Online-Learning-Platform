package com.olp.repository;

import com.olp.entity.PerformanceExportLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PerformanceExportLogRepository extends JpaRepository<PerformanceExportLog, Integer> {

    @Query("SELECT l FROM PerformanceExportLog l JOIN FETCH l.course JOIN FETCH l.requestedBy WHERE l.jobId = :jobId")
    Optional<PerformanceExportLog> findByJobIdWithDetails(@Param("jobId") String jobId);

    @Query("SELECT l FROM PerformanceExportLog l JOIN FETCH l.course JOIN FETCH l.requestedBy " +
           "WHERE l.course.id = :courseId ORDER BY l.requestedAt DESC, l.id DESC")
    List<PerformanceExportLog> findByCourseIdOrderByRequestedAtDesc(@Param("courseId") Integer courseId);

    @Query("SELECT l FROM PerformanceExportLog l JOIN FETCH l.course JOIN FETCH l.requestedBy " +
           "WHERE l.requestedBy.id = :userId ORDER BY l.requestedAt DESC, l.id DESC")
    List<PerformanceExportLog> findByRequestedByIdOrderByRequestedAtDesc(@Param("userId") Integer userId);
}
