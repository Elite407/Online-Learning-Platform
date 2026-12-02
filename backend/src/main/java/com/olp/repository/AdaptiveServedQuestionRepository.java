package com.olp.repository;

import com.olp.entity.AdaptiveServedQuestion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface AdaptiveServedQuestionRepository extends JpaRepository<AdaptiveServedQuestion, Integer> {
    @Query("SELECT asq FROM AdaptiveServedQuestion asq WHERE asq.session.id = :sessionId ORDER BY asq.orderIndex ASC")
    List<AdaptiveServedQuestion> findBySessionIdOrderByOrderIndex(@Param("sessionId") Integer sessionId);

    @Query("SELECT asq.question.id FROM AdaptiveServedQuestion asq WHERE asq.session.id = :sessionId")
    List<Integer> findServedQuestionIdsBySessionId(@Param("sessionId") Integer sessionId);
}