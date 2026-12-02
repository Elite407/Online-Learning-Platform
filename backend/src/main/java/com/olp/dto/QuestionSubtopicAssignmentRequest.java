package com.olp.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;

public class QuestionSubtopicAssignmentRequest {
    @NotEmpty
    @Valid
    private List<TagWeightItem> tags;

    public static class TagWeightItem {
        @NotNull
        private Integer subtopicId;
        @NotNull
        @DecimalMin("0.001")
        @DecimalMax("1.000")
        private BigDecimal weight = BigDecimal.ONE;
        private String source = "MANUAL";

        public Integer getSubtopicId() { return subtopicId; }
        public void setSubtopicId(Integer subtopicId) { this.subtopicId = subtopicId; }
        public BigDecimal getWeight() { return weight; }
        public void setWeight(BigDecimal weight) { this.weight = weight; }
        public String getSource() { return source; }
        public void setSource(String source) { this.source = source; }
    }

    public List<TagWeightItem> getTags() { return tags; }
    public void setTags(List<TagWeightItem> tags) { this.tags = tags; }
}
