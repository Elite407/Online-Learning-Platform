package com.olp.repository;

import com.olp.entity.SubtopicCooccurrence;
import com.olp.entity.SubtopicCooccurrenceId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface SubtopicCooccurrenceRepository extends JpaRepository<SubtopicCooccurrence, SubtopicCooccurrenceId> {
    @Query("SELECT sc FROM SubtopicCooccurrence sc WHERE sc.subtopicAId = :subtopicId OR sc.subtopicBId = :subtopicId ORDER BY sc.score DESC")
    List<SubtopicCooccurrence> findNeighbors(@Param("subtopicId") Integer subtopicId);
}