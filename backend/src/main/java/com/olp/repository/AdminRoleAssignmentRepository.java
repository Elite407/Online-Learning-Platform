package com.olp.repository;

import com.olp.entity.AdminRoleAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AdminRoleAssignmentRepository extends JpaRepository<AdminRoleAssignment, Integer> {

    @Query("SELECT a FROM AdminRoleAssignment a JOIN FETCH a.user WHERE a.user.id = :userId")
    Optional<AdminRoleAssignment> findByUserId(@Param("userId") Integer userId);

    @Query("SELECT a FROM AdminRoleAssignment a JOIN FETCH a.user ORDER BY a.updatedAt DESC")
    List<AdminRoleAssignment> findAllWithUser();
}