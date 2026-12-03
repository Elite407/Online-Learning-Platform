package com.olp.repository;

import com.olp.entity.AiTokenUsage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

public interface AiTokenUsageRepository extends JpaRepository<AiTokenUsage, Long> {

    @Query("SELECT COALESCE(SUM(u.promptTokens + u.completionTokens), 0) " +
           "FROM AiTokenUsage u WHERE u.userId = :userId AND u.usedByok = false AND u.createdAt >= :since")
    long sumPlatformTokensSince(@Param("userId") Integer userId, @Param("since") LocalDateTime since);

    @Query("SELECT COALESCE(SUM(u.promptTokens + u.completionTokens), 0) " +
           "FROM AiTokenUsage u WHERE u.userId = :userId AND u.createdAt >= :since")
    long sumAllTokensSince(@Param("userId") Integer userId, @Param("since") LocalDateTime since);
}
