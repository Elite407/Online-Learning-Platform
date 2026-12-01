package com.olp.repository;

import com.olp.entity.QuestionStats;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface QuestionStatsRepository extends JpaRepository<QuestionStats, Integer> {
}