package com.olp.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "student_subtopic_mastery",
    uniqueConstraints = @UniqueConstraint(name = "uq_mastery_student_subtopic", columnNames = {"student_id", "subtopic_id"})
)
public class StudentSubtopicMastery {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "subtopic_id", nullable = false)
    private Subtopic subtopic;

    @Column(nullable = false, precision = 6, scale = 3)
    private BigDecimal theta = BigDecimal.ZERO;

    @Column(nullable = false)
    private Integer attempts = 0;

    @Column(name = "correct_count", nullable = false)
    private Integer correctCount = 0;

    @Column(name = "half_life_days", nullable = false, precision = 7, scale = 3)
    private BigDecimal halfLifeDays = BigDecimal.ONE;

    @Column(name = "last_seen_at")
    private LocalDateTime lastSeenAt;

    @Column(name = "last_correct_at")
    private LocalDateTime lastCorrectAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public StudentSubtopicMastery() {}

    public StudentSubtopicMastery(User student, Subtopic subtopic) {
        this.student = student;
        this.subtopic = subtopic;
    }

    @PrePersist
    @PreUpdate
    protected void onSave() {
        this.updatedAt = LocalDateTime.now();
        if (this.theta == null) this.theta = BigDecimal.ZERO;
        if (this.attempts == null) this.attempts = 0;
        if (this.correctCount == null) this.correctCount = 0;
        if (this.halfLifeDays == null) this.halfLifeDays = BigDecimal.ONE;
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public User getStudent() { return student; }
    public void setStudent(User student) { this.student = student; }
    public Subtopic getSubtopic() { return subtopic; }
    public void setSubtopic(Subtopic subtopic) { this.subtopic = subtopic; }
    public BigDecimal getTheta() { return theta; }
    public void setTheta(BigDecimal theta) { this.theta = theta; }
    public Integer getAttempts() { return attempts; }
    public void setAttempts(Integer attempts) { this.attempts = attempts; }
    public Integer getCorrectCount() { return correctCount; }
    public void setCorrectCount(Integer correctCount) { this.correctCount = correctCount; }
    public BigDecimal getHalfLifeDays() { return halfLifeDays; }
    public void setHalfLifeDays(BigDecimal halfLifeDays) { this.halfLifeDays = halfLifeDays; }
    public LocalDateTime getLastSeenAt() { return lastSeenAt; }
    public void setLastSeenAt(LocalDateTime lastSeenAt) { this.lastSeenAt = lastSeenAt; }
    public LocalDateTime getLastCorrectAt() { return lastCorrectAt; }
    public void setLastCorrectAt(LocalDateTime lastCorrectAt) { this.lastCorrectAt = lastCorrectAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}