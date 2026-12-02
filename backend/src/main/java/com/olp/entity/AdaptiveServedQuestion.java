package com.olp.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "adaptive_served_questions",
    uniqueConstraints = @UniqueConstraint(name = "uq_adaptive_served_session_question", columnNames = {"session_id", "question_id"})
)
public class AdaptiveServedQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id", nullable = false)
    private AdaptiveQuizSession session;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "question_id", nullable = false)
    private Question question;

    @Column(name = "order_index", nullable = false)
    private Integer orderIndex;

    @Column(name = "predicted_p_correct", precision = 5, scale = 4)
    private BigDecimal predictedPCorrect;

    @Column(name = "final_score", precision = 8, scale = 4)
    private BigDecimal finalScore;

    @Column(name = "score_breakdown", columnDefinition = "TEXT")
    private String scoreBreakdown;

    @Column(name = "source_tag", length = 40)
    private String sourceTag;

    @Column(name = "served_at", nullable = false, updatable = false)
    private LocalDateTime servedAt;

    public AdaptiveServedQuestion() {}

    @PrePersist
    protected void onCreate() {
        if (this.servedAt == null) this.servedAt = LocalDateTime.now();
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public AdaptiveQuizSession getSession() { return session; }
    public void setSession(AdaptiveQuizSession session) { this.session = session; }
    public Question getQuestion() { return question; }
    public void setQuestion(Question question) { this.question = question; }
    public Integer getOrderIndex() { return orderIndex; }
    public void setOrderIndex(Integer orderIndex) { this.orderIndex = orderIndex; }
    public BigDecimal getPredictedPCorrect() { return predictedPCorrect; }
    public void setPredictedPCorrect(BigDecimal predictedPCorrect) { this.predictedPCorrect = predictedPCorrect; }
    public BigDecimal getFinalScore() { return finalScore; }
    public void setFinalScore(BigDecimal finalScore) { this.finalScore = finalScore; }
    public String getScoreBreakdown() { return scoreBreakdown; }
    public void setScoreBreakdown(String scoreBreakdown) { this.scoreBreakdown = scoreBreakdown; }
    public String getSourceTag() { return sourceTag; }
    public void setSourceTag(String sourceTag) { this.sourceTag = sourceTag; }
    public LocalDateTime getServedAt() { return servedAt; }
    public void setServedAt(LocalDateTime servedAt) { this.servedAt = servedAt; }
}