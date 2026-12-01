package com.olp.service;

import com.olp.entity.*;
import com.olp.repository.QuestionStatsRepository;
import com.olp.repository.QuestionSubtopicRepository;
import com.olp.repository.StudentSubtopicMasteryRepository;
import com.olp.repository.SubtopicRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class MasteryService {

    public static final double K0 = 0.25;
    public static final double K_ITEM = 0.08;

    private final StudentSubtopicMasteryRepository masteryRepository;
    private final QuestionStatsRepository questionStatsRepository;
    private final SubtopicRepository subtopicRepository;
    private final QuestionSubtopicRepository questionSubtopicRepository;

    public MasteryService(
            StudentSubtopicMasteryRepository masteryRepository,
            QuestionStatsRepository questionStatsRepository,
            SubtopicRepository subtopicRepository,
            QuestionSubtopicRepository questionSubtopicRepository) {
        this.masteryRepository = masteryRepository;
        this.questionStatsRepository = questionStatsRepository;
        this.subtopicRepository = subtopicRepository;
        this.questionSubtopicRepository = questionSubtopicRepository;
    }

    @Transactional
    public void seedColdStartMastery(User student, Course course) {
        if (student == null || course == null) return;
        List<Subtopic> subtopics = subtopicRepository.findByCourseId(course.getId());
        for (Subtopic subtopic : subtopics) {
            if (masteryRepository.findByStudentIdAndSubtopicId(student.getId(), subtopic.getId()).isEmpty()) {
                masteryRepository.save(new StudentSubtopicMastery(student, subtopic));
            }
        }
    }

    @Transactional
    public void recordOutcome(User student, Question question, BigDecimal outcomeFraction, Integer responseSeconds) {
        if (student == null || question == null || outcomeFraction == null) return;

        double outcome = Math.max(0.0, Math.min(1.0, outcomeFraction.doubleValue()));
        LocalDateTime now = LocalDateTime.now();

        QuestionStats stats = questionStatsRepository.findById(question.getId())
                .orElseGet(() -> new QuestionStats(question, BigDecimal.valueOf(difficultyPrior(question.getDifficulty()))));
        double beta = stats.getEloDifficulty() != null ? stats.getEloDifficulty().doubleValue() : 0.0;

        List<QuestionSubtopic> tags = questionSubtopicRepository.findByQuestionIdWithSubtopic(question.getId());
        if ((tags == null || tags.isEmpty()) && question.getSubtopics() != null) {
            tags = question.getSubtopics();
        }
        if (tags == null) tags = List.of();

        double sumWeights = 0.0;
        double weightedThetaSum = 0.0;
        Map<QuestionSubtopic, StudentSubtopicMastery> masteryMap = new LinkedHashMap<>();

        for (QuestionSubtopic qs : tags) {
            if (qs.getSubtopic() == null) continue;
            double w = qs.getWeight() != null ? qs.getWeight().doubleValue() : 1.0;
            StudentSubtopicMastery m = masteryRepository
                    .findByStudentIdAndSubtopicId(student.getId(), qs.getSubtopic().getId())
                    .orElseGet(() -> new StudentSubtopicMastery(student, qs.getSubtopic()));
            masteryMap.put(qs, m);
            weightedThetaSum += w * m.getTheta().doubleValue();
            sumWeights += w;
        }

        double thetaEff = sumWeights > 0 ? weightedThetaSum / sumWeights : 0.0;
        double pCorrect = sigmoid(thetaEff - beta);
        double error = outcome - pCorrect;

        for (Map.Entry<QuestionSubtopic, StudentSubtopicMastery> entry : masteryMap.entrySet()) {
            QuestionSubtopic qs = entry.getKey();
            StudentSubtopicMastery m = entry.getValue();
            double w = qs.getWeight() != null ? qs.getWeight().doubleValue() : 1.0;
            double normalizedW = sumWeights > 0 ? (w / sumWeights) : 1.0;

            int attempts = m.getAttempts() != null ? m.getAttempts() : 0;
            double k = K0 / (1.0 + attempts / 10.0);
            double newTheta = m.getTheta().doubleValue() + k * normalizedW * error;

            m.setTheta(BigDecimal.valueOf(newTheta).setScale(3, RoundingMode.HALF_UP));
            m.setAttempts(attempts + 1);
            if (outcome >= 0.999) {
                m.setCorrectCount((m.getCorrectCount() != null ? m.getCorrectCount() : 0) + 1);
                double hl = m.getHalfLifeDays() != null ? m.getHalfLifeDays().doubleValue() : 1.0;
                if (m.getLastCorrectAt() != null && Duration.between(m.getLastCorrectAt(), now).toHours() >= 12) {
                    hl = Math.min(365.0, hl * 2.0);
                }
                m.setHalfLifeDays(BigDecimal.valueOf(hl).setScale(3, RoundingMode.HALF_UP));
                m.setLastCorrectAt(now);
            } else {
                double hl = m.getHalfLifeDays() != null ? m.getHalfLifeDays().doubleValue() : 1.0;
                m.setHalfLifeDays(BigDecimal.valueOf(Math.max(0.25, hl * 0.5)).setScale(3, RoundingMode.HALF_UP));
            }
            m.setLastSeenAt(now);
            masteryRepository.save(m);
        }

        int served = stats.getTimesServed() != null ? stats.getTimesServed() : 0;
        int correct = stats.getTimesCorrect() != null ? stats.getTimesCorrect() : 0;
        double newBeta = beta - K_ITEM * error;
        stats.setEloDifficulty(BigDecimal.valueOf(newBeta).setScale(3, RoundingMode.HALF_UP));
        stats.setTimesServed(served + 1);
        if (outcome >= 0.999) stats.setTimesCorrect(correct + 1);
        if (responseSeconds != null && responseSeconds >= 0) {
            double oldAvg = stats.getAvgSeconds() != null ? stats.getAvgSeconds().doubleValue() : responseSeconds;
            double updatedAvg = (oldAvg * served + responseSeconds) / (served + 1.0);
            stats.setAvgSeconds(BigDecimal.valueOf(updatedAvg).setScale(2, RoundingMode.HALF_UP));
        }
        questionStatsRepository.save(stats);
    }

    public double computeRecallProbability(StudentSubtopicMastery mastery, LocalDateTime now) {
        if (mastery == null || mastery.getLastCorrectAt() == null) return 0.5;
        double days = Math.max(0.0, Duration.between(mastery.getLastCorrectAt(), now).toMinutes() / 1440.0);
        double halfLife = mastery.getHalfLifeDays() != null ? mastery.getHalfLifeDays().doubleValue() : 1.0;
        if (halfLife <= 0.0) halfLife = 1.0;
        return Math.pow(2.0, -days / halfLife);
    }

    @Transactional(readOnly = true)
    public List<StudentSubtopicMastery> getStudentMasteryForCourse(Integer studentId, Integer courseId) {
        if (studentId == null || courseId == null) return List.of();
        return masteryRepository.findByStudentIdAndCourseId(studentId, courseId);
    }

    public static double sigmoid(double x) {
        return 1.0 / (1.0 + Math.exp(-x));
    }

    public static double difficultyPrior(String difficulty) {
        if (difficulty == null) return 0.0;
        return switch (difficulty.trim().toUpperCase()) {
            case "EASY" -> -0.5;
            case "HARD" -> 0.5;
            default -> 0.0;
        };
    }
}
