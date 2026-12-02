package com.olp.dto;

/**
 * Drop-off and completion statistics per lesson/lecture (FR-I45).
 */
public class LessonDropOffDto {

    private Integer itemId;
    private String itemType; // "LESSON" or "LECTURE"
    private String title;
    private int orderIndex;
    private Integer durationSeconds;
    private long completedStudentsCount;
    private double completionRate; // % of total enrolled students who completed this lesson
    private long dropOffCount; // Number of students who completed prior lesson but not this one
    private double dropOffRate; // % drop-off relative to previous lesson
    private double retentionRate; // % retention relative to total enrolled students
    private long totalWatchTimeSeconds;
    private double averageWatchTimeSeconds;

    public LessonDropOffDto() {}

    public LessonDropOffDto(Integer itemId, String itemType, String title, int orderIndex,
                            Integer durationSeconds, long completedStudentsCount, double completionRate,
                            long dropOffCount, double dropOffRate, double retentionRate,
                            long totalWatchTimeSeconds, double averageWatchTimeSeconds) {
        this.itemId = itemId;
        this.itemType = itemType;
        this.title = title;
        this.orderIndex = orderIndex;
        this.durationSeconds = durationSeconds;
        this.completedStudentsCount = completedStudentsCount;
        this.completionRate = completionRate;
        this.dropOffCount = dropOffCount;
        this.dropOffRate = dropOffRate;
        this.retentionRate = retentionRate;
        this.totalWatchTimeSeconds = totalWatchTimeSeconds;
        this.averageWatchTimeSeconds = averageWatchTimeSeconds;
    }

    public Integer getItemId() {
        return itemId;
    }

    public void setItemId(Integer itemId) {
        this.itemId = itemId;
    }

    public String getItemType() {
        return itemType;
    }

    public void setItemType(String itemType) {
        this.itemType = itemType;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public int getOrderIndex() {
        return orderIndex;
    }

    public void setOrderIndex(int orderIndex) {
        this.orderIndex = orderIndex;
    }

    public Integer getDurationSeconds() {
        return durationSeconds;
    }

    public void setDurationSeconds(Integer durationSeconds) {
        this.durationSeconds = durationSeconds;
    }

    public long getCompletedStudentsCount() {
        return completedStudentsCount;
    }

    public void setCompletedStudentsCount(long completedStudentsCount) {
        this.completedStudentsCount = completedStudentsCount;
    }

    public double getCompletionRate() {
        return completionRate;
    }

    public void setCompletionRate(double completionRate) {
        this.completionRate = completionRate;
    }

    public long getDropOffCount() {
        return dropOffCount;
    }

    public void setDropOffCount(long dropOffCount) {
        this.dropOffCount = dropOffCount;
    }

    public double getDropOffRate() {
        return dropOffRate;
    }

    public void setDropOffRate(double dropOffRate) {
        this.dropOffRate = dropOffRate;
    }

    public double getRetentionRate() {
        return retentionRate;
    }

    public void setRetentionRate(double retentionRate) {
        this.retentionRate = retentionRate;
    }

    public long getTotalWatchTimeSeconds() {
        return totalWatchTimeSeconds;
    }

    public void setTotalWatchTimeSeconds(long totalWatchTimeSeconds) {
        this.totalWatchTimeSeconds = totalWatchTimeSeconds;
    }

    public double getAverageWatchTimeSeconds() {
        return averageWatchTimeSeconds;
    }

    public void setAverageWatchTimeSeconds(double averageWatchTimeSeconds) {
        this.averageWatchTimeSeconds = averageWatchTimeSeconds;
    }
}
