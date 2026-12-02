package com.olp.repository;

import java.util.List;
import com.olp.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Integer> {

    // Spring Data JPA generates the query automatically from the method name
    Optional<User> findByEmail(String email);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> lockForPhoneVerification(@Param("id") Integer id);

    Optional<User> findByPhoneNumber(String phoneNumber);

    // Used to check for duplicate email during registration
    boolean existsByEmail(String email);

    boolean existsByPhoneNumber(String phoneNumber);

    // Find users by role and account status with pagination (e.g., pending instructors)
    Page<User> findByRoleAndAccountStatus(String role, String accountStatus, Pageable pageable);

    @Query("SELECT u FROM User u WHERE LOWER(u.role) = LOWER(:role)")
    java.util.List<User> findAllByRoleIgnoreCase(@Param("role") String role);

    // Find users by account status with pagination
    Page<User> findByAccountStatus(String accountStatus, Pageable pageable);

    // Filter users by role, status, and search string (matching name or email)
    // ADM-033: Exclude soft-deleted users from default admin directory and role counts
    @Query("SELECT u FROM User u WHERE " +
           "u.isDeleted = false AND " +
           "(CAST(:role AS string) IS NULL OR u.role = :role) AND " +
           "(CAST(:status AS string) IS NULL OR u.accountStatus = :status) AND " +
           "(CAST(:search AS string) IS NULL OR LOWER(u.name) LIKE CONCAT('%', LOWER(CAST(:search AS string)), '%') OR LOWER(u.email) LIKE CONCAT('%', LOWER(CAST(:search AS string)), '%'))")
    Page<User> findUsersWithFilters(
            @Param("role") String role,
            @Param("status") String status,
            @Param("search") String search,
            Pageable pageable);

    @Query("SELECT u.role, COUNT(u) FROM User u WHERE u.isDeleted = false GROUP BY u.role")
    List<Object[]> countUsersByRole();
}
