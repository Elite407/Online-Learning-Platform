package com.olp.repository;

import com.olp.entity.LectureProgress;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface LectureProgressRepository extends JpaRepository<LectureProgress, Integer> {

    boolean existsByStudentIdAndLectureId(Integer studentId, Integer lectureId);

    boolean existsByLectureId(Integer lectureId);

    long countByLectureId(Integer lectureId);

    Optional<LectureProgress> findByStudentIdAndLectureId(Integer studentId, Integer lectureId);

    void deleteByStudentIdAndLectureId(Integer studentId, Integer lectureId);

    @Query("SELECT lp.lectureId FROM LectureProgress lp WHERE lp.studentId = :studentId AND lp.lectureId IN :lectureIds")
    List<Integer> findCompletedLectureIdsByStudentId(@Param("studentId") Integer studentId, @Param("lectureIds") Collection<Integer> lectureIds);

    @Query("SELECT COUNT(lp) FROM LectureProgress lp WHERE lp.studentId = :studentId AND lp.lectureId IN :lectureIds")
    long countCompletedByStudentIdAndLectureIds(@Param("studentId") Integer studentId, @Param("lectureIds") Collection<Integer> lectureIds);

    @Query("SELECT lp FROM LectureProgress lp WHERE lp.lectureId IN :lectureIds")
    List<LectureProgress> findByLectureIdIn(@Param("lectureIds") Collection<Integer> lectureIds);

    @Query("SELECT lp FROM LectureProgress lp WHERE lp.lectureId IN :lectureIds AND lp.completedAt >= :startDate AND lp.completedAt <= :endDate")
    List<LectureProgress> findByLectureIdInAndCompletedAtBetween(
            @Param("lectureIds") Collection<Integer> lectureIds,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate);

    @Query("SELECT lp FROM LectureProgress lp WHERE lp.studentId = :studentId AND lp.lectureId IN :lectureIds")
    List<LectureProgress> findByStudentIdAndLectureIdIn(
            @Param("studentId") Integer studentId,
            @Param("lectureIds") Collection<Integer> lectureIds);

    @Query("SELECT COUNT(DISTINCT lp.studentId) FROM LectureProgress lp WHERE lp.lectureId IN :lectureIds AND lp.completedAt >= :startDate AND lp.completedAt <= :endDate")
    long countDistinctStudentsByLectureIdInAndCompletedAtBetween(
            @Param("lectureIds") Collection<Integer> lectureIds,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate);

    @Query("SELECT COALESCE(SUM(lp.playbackPositionSeconds), 0) FROM LectureProgress lp WHERE lp.lectureId IN :lectureIds")
    long sumPlaybackPositionSecondsByLectureIdIn(@Param("lectureIds") Collection<Integer> lectureIds);

    @Query("SELECT COALESCE(SUM(lp.playbackPositionSeconds), 0) FROM LectureProgress lp WHERE lp.lectureId IN :lectureIds AND lp.completedAt >= :startDate AND lp.completedAt <= :endDate")
    long sumPlaybackPositionSecondsByLectureIdInAndCompletedAtBetween(
            @Param("lectureIds") Collection<Integer> lectureIds,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate);
}
