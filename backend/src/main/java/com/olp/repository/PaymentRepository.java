package com.olp.repository;

import com.olp.entity.Payment;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Integer> {

    @Query("select p.orderId from Payment p where p.status = 'created' and p.createdAt < :before order by p.id")
    List<String> findExpiredOrderIds(@Param("before") LocalDateTime before);

    Optional<Payment> findByOrderId(String orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Payment p WHERE p.orderId = :orderId")
    Optional<Payment> findByOrderIdForUpdate(@Param("orderId") String orderId);

    Optional<Payment> findByOrderIdIgnoreCase(String orderId);

    Optional<Payment> findByInvoiceNumber(String invoiceNumber);

    Optional<Payment> findByPaymentId(String paymentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Payment p WHERE p.paymentId = :paymentId")
    Optional<Payment> findByPaymentIdForUpdate(@Param("paymentId") String paymentId);

    List<Payment> findByStudentIdOrderByCreatedAtDesc(Integer studentId);

    @EntityGraph(attributePaths = {"student", "course", "course.instructor"})
    List<Payment> findAllByOrderByCreatedAtDesc();

    boolean existsByStudentIdAndCourseIdAndStatus(Integer studentId, Integer courseId, String status);

    @EntityGraph(attributePaths = {"student", "course", "course.instructor"})
    Page<Payment> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    @Query("SELECT COUNT(p), COALESCE(SUM(p.amount), 0) FROM Payment p WHERE LOWER(p.status) = 'success'")
    List<Object[]> summarizeSuccessfulPayments();

    /**
     * FR-I48 / FR-PG04: Fetches strictly confirmed ('success') payment ledger transactions
     * for the given instructor courses and optional date window.
     */
    @Query("SELECT p FROM Payment p " +
           "JOIN FETCH p.course c " +
           "JOIN FETCH p.student s " +
           "WHERE c.id IN :courseIds " +
           "AND LOWER(p.status) = 'success' " +
           "AND (CAST(:startDate AS timestamp) IS NULL OR p.createdAt >= :startDate) " +
           "AND (CAST(:endDate AS timestamp) IS NULL OR p.createdAt <= :endDate) " +
           "ORDER BY p.createdAt DESC, p.id DESC")
    List<Payment> findConfirmedPaymentsForEarnings(
            @Param("courseIds") Collection<Integer> courseIds,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate);
}
