package com.olp.repository;

import com.olp.entity.InstructorPayout;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface InstructorPayoutRepository extends JpaRepository<InstructorPayout, Integer> {

    @Query("SELECT p FROM InstructorPayout p JOIN FETCH p.instructor WHERE p.gatewayReference = :gatewayReference")
    Optional<InstructorPayout> findByGatewayReference(@Param("gatewayReference") String gatewayReference);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM InstructorPayout p JOIN FETCH p.instructor WHERE p.gatewayReference = :gatewayReference")
    Optional<InstructorPayout> findByGatewayReferenceForUpdate(@Param("gatewayReference") String gatewayReference);

    @Query("SELECT p FROM InstructorPayout p JOIN FETCH p.instructor WHERE p.instructor.id = :instructorId ORDER BY p.payoutDate DESC, p.id DESC")
    List<InstructorPayout> findByInstructorIdOrderByPayoutDateDesc(@Param("instructorId") Integer instructorId);

    @Query("SELECT p FROM InstructorPayout p JOIN FETCH p.instructor ORDER BY p.payoutDate DESC, p.id DESC")
    List<InstructorPayout> findAllOrderByPayoutDateDesc();
}
