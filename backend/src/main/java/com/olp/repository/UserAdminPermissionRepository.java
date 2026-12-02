package com.olp.repository;

import com.olp.entity.UserAdminPermission;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * ADM-027 (FR-A04): Repository for sub-admin permission grants.
 */
@Repository
public interface UserAdminPermissionRepository extends JpaRepository<UserAdminPermission, Integer> {

    @Query("SELECT p FROM UserAdminPermission p WHERE p.user.id = :userId ORDER BY p.permission ASC")
    List<UserAdminPermission> findByUserId(@Param("userId") Integer userId);

    @Modifying
    @Query("DELETE FROM UserAdminPermission p WHERE p.user.id = :userId")
    void deleteByUserId(@Param("userId") Integer userId);
}
