package com.olp.repository;

import com.olp.entity.QuestionSubtopic;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface QuestionSubtopicRepository extends JpaRepository<QuestionSubtopic, Integer> {
    @Query("SELECT qs FROM QuestionSubtopic qs JOIN FETCH qs.subtopic WHERE qs.question.id = :questionId")
    List<QuestionSubtopic> findByQuestionIdWithSubtopic(@Param("questionId") Integer questionId);

    @Query("SELECT qs FROM QuestionSubtopic qs WHERE qs.subtopic.id IN :subtopicIds")
    List<QuestionSubtopic> findBySubtopicIds(@Param("subtopicIds") List<Integer> subtopicIds);
}