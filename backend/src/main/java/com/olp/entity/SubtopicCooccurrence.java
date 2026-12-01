// SubtopicCooccurrence.java
package com.olp.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "subtopic_cooccurrence")
@IdClass(SubtopicCooccurrenceId.class)
public class SubtopicCooccurrence {

    @Id
    @Column(name = "subtopic_a_id", nullable = false)
    private Integer subtopicAId;

    @Id
    @Column(name = "subtopic_b_id", nullable = false)
    private Integer subtopicBId;

    @Column(nullable = false, precision = 6, scale = 4)
    private BigDecimal score;

    @Column(name = "computed_at", nullable = false)
    private LocalDateTime computedAt;

    public SubtopicCooccurrence() {}

    @PrePersist
    @PreUpdate
    protected void onSave() {
        if (this.computedAt == null) this.computedAt = LocalDateTime.now();
    }

    public Integer getSubtopicAId() { return subtopicAId; }
    public void setSubtopicAId(Integer subtopicAId) { this.subtopicAId = subtopicAId; }
    public Integer getSubtopicBId() { return subtopicBId; }
    public void setSubtopicBId(Integer subtopicBId) { this.subtopicBId = subtopicBId; }
    public BigDecimal getScore() { return score; }
    public void setScore(BigDecimal score) { this.score = score; }
    public LocalDateTime getComputedAt() { return computedAt; }
    public void setComputedAt(LocalDateTime computedAt) { this.computedAt = computedAt; }
}