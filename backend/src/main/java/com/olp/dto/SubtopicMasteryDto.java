package com.olp.dto;

import java.math.BigDecimal;

public class SubtopicMasteryDto {
    private Integer subtopicId;
    private String name;
    private String slug;
    private BigDecimal theta;
    private Integer attempts;
    private Integer correctCount;
    private BigDecimal halfLifeDays;
    private Double recallProbability;

    public Integer getSubtopicId() { return subtopicId; }
    public void setSubtopicId(Integer subtopicId) { this.subtopicId = subtopicId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }
    public BigDecimal getTheta() { return theta; }
    public void setTheta(BigDecimal theta) { this.theta = theta; }
    public Integer getAttempts() { return attempts; }
    public void setAttempts(Integer attempts) { this.attempts = attempts; }
    public Integer getCorrectCount() { return correctCount; }
    public void setCorrectCount(Integer correctCount) { this.correctCount = correctCount; }
    public BigDecimal getHalfLifeDays() { return halfLifeDays; }
    public void setHalfLifeDays(BigDecimal halfLifeDays) { this.halfLifeDays = halfLifeDays; }
    public Double getRecallProbability() { return recallProbability; }
    public void setRecallProbability(Double recallProbability) { this.recallProbability = recallProbability; }
}
