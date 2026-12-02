package com.olp.repository;

import com.olp.entity.InstructorPayoutStatement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface InstructorPayoutStatementRepository extends JpaRepository<InstructorPayoutStatement, Integer> {

    @Query("SELECT s FROM InstructorPayoutStatement s JOIN FETCH s.instructor JOIN FETCH s.issuedBy WHERE s.id = :id")
    Optional<InstructorPayoutStatement> findByIdWithUsers(@Param("id") Integer id);

    @Query("SELECT s FROM InstructorPayoutStatement s JOIN FETCH s.instructor JOIN FETCH s.issuedBy WHERE s.statementSeriesKey = :seriesKey ORDER BY s.versionNumber DESC")
    List<InstructorPayoutStatement> findBySeriesKeyOrderByVersionDesc(@Param("seriesKey") String seriesKey);

    @Query("SELECT s FROM InstructorPayoutStatement s JOIN FETCH s.instructor JOIN FETCH s.issuedBy WHERE s.instructor.id = :instructorId ORDER BY s.periodStart DESC, s.versionNumber DESC, s.id DESC")
    List<InstructorPayoutStatement> findByInstructorIdOrderByPeriodDesc(@Param("instructorId") Integer instructorId);

    @Query("SELECT s FROM InstructorPayoutStatement s JOIN FETCH s.instructor JOIN FETCH s.issuedBy ORDER BY s.periodStart DESC, s.versionNumber DESC, s.id DESC")
    List<InstructorPayoutStatement> findAllOrderByPeriodDesc();
}
