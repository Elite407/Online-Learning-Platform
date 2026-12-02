package com.olp.repository;

import com.olp.entity.ContentReport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * ADM-035 & ADM-037: Repository for moderation reports ordered by severity and age.
 */
@Repository
public interface ContentReportRepository extends JpaRepository<ContentReport, Integer> {

    @Query("SELECT r FROM ContentReport r WHERE " +
           "(CAST(:status AS string) IS NULL OR r.status = :status) AND " +
           "(CAST(:targetType AS string) IS NULL OR r.targetType = :targetType) AND " +
           "(CAST(:severity AS string) IS NULL OR r.severity = :severity) " +
           "ORDER BY r.severityRank DESC, r.createdAt ASC")
    List<ContentReport> findQueuePrioritized(
            @Param("status") String status,
            @Param("targetType") String targetType,
            @Param("severity") String severity);
}
