package com.olp.dto;

import jakarta.validation.constraints.NotBlank;

public class SubtopicRequest {
    @NotBlank
    private String name;
    private String slug;
    private Integer parentId;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }
    public Integer getParentId() { return parentId; }
    public void setParentId(Integer parentId) { this.parentId = parentId; }
}
