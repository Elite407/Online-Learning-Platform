package com.olp.repository;

import com.olp.entity.GamificationAdminLimit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface GamificationAdminLimitRepository extends JpaRepository<GamificationAdminLimit, Integer> {

    @Query("SELECT l FROM GamificationAdminLimit l LEFT JOIN FETCH l.updatedBy ORDER BY l.id DESC")
    List<GamificationAdminLimit> findAllOrderByIdDesc();
}
