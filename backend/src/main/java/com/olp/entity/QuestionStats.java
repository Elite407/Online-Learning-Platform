package com.olp.entity;

import jakarta.persistence.*;
import org.springframework.data.domain.Persistable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "question_stats")
public class QuestionStats implements Persistable<Integer> {

    @Id
    @Column(name = "question_id")
    private Integer questionId;

    @OneToOne(fetch = FetchType.LAZY)
    @MapsId
    @JoinColumn(name = "question_id")
    private Question question;

    @Column(name = "elo_difficulty", nullable = false, precision = 6, scale = 3)
    private BigDecimal eloDifficulty = BigDecimal.ZERO;

    @Column(name = "times_served", nullable = false)
    private Integer timesServed = 0;

    @Column(name = "times_correct", nullable = false)
    private Integer timesCorrect = 0;

    @Column(name = "avg_seconds", precision = 8, scale = 2)
    private BigDecimal avgSeconds;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Transient
    private boolean isNew = true;

    public QuestionStats() {}

    public QuestionStats(Question question, BigDecimal initialDifficulty) {
        this.question = question;
        if (question != null) this.questionId = question.getId();
        if (initialDifficulty != null) this.eloDifficulty = initialDifficulty;
    }

    @PostLoad
    @PostPersist
    protected void markNotNew() {
        this.isNew = false;
    }

    @PrePersist
    @PreUpdate
    protected void onSave() {
        this.updatedAt = LocalDateTime.now();
        if (this.eloDifficulty == null) this.eloDifficulty = BigDecimal.ZERO;
        if (this.timesServed == null) this.timesServed = 0;
        if (this.timesCorrect == null) this.timesCorrect = 0;
    }

    @Override
    public Integer getId() { return questionId; }

    @Override
    public boolean isNew() { return isNew || questionId == null; }

    public Integer getQuestionId() { return questionId; }
    public void setQuestionId(Integer questionId) { this.questionId = questionId; }
    public Question getQuestion() { return question; }
    public void setQuestion(Question question) { this.question = question; }
    public BigDecimal getEloDifficulty() { return eloDifficulty; }
    public void setEloDifficulty(BigDecimal eloDifficulty) { this.eloDifficulty = eloDifficulty; }
    public Integer getTimesServed() { return timesServed; }
    public void setTimesServed(Integer timesServed) { this.timesServed = timesServed; }
    public Integer getTimesCorrect() { return timesCorrect; }
    public void setTimesCorrect(Integer timesCorrect) { this.timesCorrect = timesCorrect; }
    public BigDecimal getAvgSeconds() { return avgSeconds; }
    public void setAvgSeconds(BigDecimal avgSeconds) { this.avgSeconds = avgSeconds; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}