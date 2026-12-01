package com.olp.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "question_subtopics",
    uniqueConstraints = @UniqueConstraint(name = "uq_question_subtopics", columnNames = {"question_id", "subtopic_id"})
)
public class QuestionSubtopic {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "question_id", nullable = false)
    private Question question;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "subtopic_id", nullable = false)
    private Subtopic subtopic;

    @Column(nullable = false, precision = 4, scale = 3)
    private BigDecimal weight = BigDecimal.ONE;

    @Column(nullable = false, length = 20)
    private String source = "MANUAL";

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public QuestionSubtopic() {}

    public QuestionSubtopic(Question question, Subtopic subtopic, BigDecimal weight, String source) {
        this.question = question;
        this.subtopic = subtopic;
        if (weight != null) this.weight = weight;
        if (source != null) this.source = source;
    }

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) this.createdAt = LocalDateTime.now();
        if (this.weight == null) this.weight = BigDecimal.ONE;
        if (this.source == null) this.source = "MANUAL";
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public Question getQuestion() { return question; }
    public void setQuestion(Question question) { this.question = question; }
    public Subtopic getSubtopic() { return subtopic; }
    public void setSubtopic(Subtopic subtopic) { this.subtopic = subtopic; }
    public BigDecimal getWeight() { return weight; }
    public void setWeight(BigDecimal weight) { this.weight = weight; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}