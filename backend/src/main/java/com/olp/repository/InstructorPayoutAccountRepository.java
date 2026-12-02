package com.olp.repository;

import com.olp.entity.InstructorPayoutAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InstructorPayoutAccountRepository extends JpaRepository<InstructorPayoutAccount, Integer> {

    @Query("SELECT a FROM InstructorPayoutAccount a JOIN FETCH a.instructor LEFT JOIN FETCH a.verifiedBy WHERE a.instructor.id = :instructorId")
    Optional<InstructorPayoutAccount> findByInstructorId(@Param("instructorId") Integer instructorId);

    @Query("SELECT a FROM InstructorPayoutAccount a JOIN FETCH a.instructor LEFT JOIN FETCH a.verifiedBy WHERE a.verificationStatus IN :statuses ORDER BY a.updatedAt ASC")
    List<InstructorPayoutAccount> findByVerificationStatusInOrderByUpdatedAtAsc(@Param("statuses") Collection<String> statuses);
}
