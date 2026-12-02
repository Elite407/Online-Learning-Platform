// SubtopicCooccurrenceId.java
package com.olp.entity;

import java.io.Serializable;
import java.util.Objects;

public class SubtopicCooccurrenceId implements Serializable {
    private Integer subtopicAId;
    private Integer subtopicBId;

    public SubtopicCooccurrenceId() {}

    public SubtopicCooccurrenceId(Integer subtopicAId, Integer subtopicBId) {
        this.subtopicAId = subtopicAId;
        this.subtopicBId = subtopicBId;
    }

    public Integer getSubtopicAId() { return subtopicAId; }
    public void setSubtopicAId(Integer subtopicAId) { this.subtopicAId = subtopicAId; }
    public Integer getSubtopicBId() { return subtopicBId; }
    public void setSubtopicBId(Integer subtopicBId) { this.subtopicBId = subtopicBId; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof SubtopicCooccurrenceId that)) return false;
        return Objects.equals(subtopicAId, that.subtopicAId) && Objects.equals(subtopicBId, that.subtopicBId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(subtopicAId, subtopicBId);
    }
}