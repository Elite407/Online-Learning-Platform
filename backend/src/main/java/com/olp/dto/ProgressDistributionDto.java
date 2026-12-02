package com.olp.dto;

/**
 * Progress distribution tiers across learners in a course (FR-I45).
 */
public class ProgressDistributionDto {

    private long notStartedCount;       // 0%
    private long inProgressEarlyCount;  // 1% - 25%
    private long inProgressMidCount;    // 26% - 50%
    private long inProgressAdvancedCount;// 51% - 75%
    private long nearCompletionCount;   // 76% - 99%
    private long completedCount;        // 100%

    private double notStartedPercentage;
    private double inProgressEarlyPercentage;
    private double inProgressMidPercentage;
    private double inProgressAdvancedPercentage;
    private double nearCompletionPercentage;
    private double completedPercentage;

    public ProgressDistributionDto() {}

    public ProgressDistributionDto(long notStartedCount, long inProgressEarlyCount,
                                   long inProgressMidCount, long inProgressAdvancedCount,
                                   long nearCompletionCount, long completedCount,
                                   long totalEnrolled) {
        this.notStartedCount = notStartedCount;
        this.inProgressEarlyCount = inProgressEarlyCount;
        this.inProgressMidCount = inProgressMidCount;
        this.inProgressAdvancedCount = inProgressAdvancedCount;
        this.nearCompletionCount = nearCompletionCount;
        this.completedCount = completedCount;

        if (totalEnrolled > 0) {
            this.notStartedPercentage = Math.round((notStartedCount * 100.0 / totalEnrolled) * 10.0) / 10.0;
            this.inProgressEarlyPercentage = Math.round((inProgressEarlyCount * 100.0 / totalEnrolled) * 10.0) / 10.0;
            this.inProgressMidPercentage = Math.round((inProgressMidCount * 100.0 / totalEnrolled) * 10.0) / 10.0;
            this.inProgressAdvancedPercentage = Math.round((inProgressAdvancedCount * 100.0 / totalEnrolled) * 10.0) / 10.0;
            this.nearCompletionPercentage = Math.round((nearCompletionCount * 100.0 / totalEnrolled) * 10.0) / 10.0;
            this.completedPercentage = Math.round((completedCount * 100.0 / totalEnrolled) * 10.0) / 10.0;
        }
    }

    public long getNotStartedCount() {
        return notStartedCount;
    }

    public void setNotStartedCount(long notStartedCount) {
        this.notStartedCount = notStartedCount;
    }

    public long getInProgressEarlyCount() {
        return inProgressEarlyCount;
    }

    public void setInProgressEarlyCount(long inProgressEarlyCount) {
        this.inProgressEarlyCount = inProgressEarlyCount;
    }

    public long getInProgressMidCount() {
        return inProgressMidCount;
    }

    public void setInProgressMidCount(long inProgressMidCount) {
        this.inProgressMidCount = inProgressMidCount;
    }

    public long getInProgressAdvancedCount() {
        return inProgressAdvancedCount;
    }

    public void setInProgressAdvancedCount(long inProgressAdvancedCount) {
        this.inProgressAdvancedCount = inProgressAdvancedCount;
    }

    public long getNearCompletionCount() {
        return nearCompletionCount;
    }

    public void setNearCompletionCount(long nearCompletionCount) {
        this.nearCompletionCount = nearCompletionCount;
    }

    public long getCompletedCount() {
        return completedCount;
    }

    public void setCompletedCount(long completedCount) {
        this.completedCount = completedCount;
    }

    public double getNotStartedPercentage() {
        return notStartedPercentage;
    }

    public void setNotStartedPercentage(double notStartedPercentage) {
        this.notStartedPercentage = notStartedPercentage;
    }

    public double getInProgressEarlyPercentage() {
        return inProgressEarlyPercentage;
    }

    public void setInProgressEarlyPercentage(double inProgressEarlyPercentage) {
        this.inProgressEarlyPercentage = inProgressEarlyPercentage;
    }

    public double getInProgressMidPercentage() {
        return inProgressMidPercentage;
    }

    public void setInProgressMidPercentage(double inProgressMidPercentage) {
        this.inProgressMidPercentage = inProgressMidPercentage;
    }

    public double getInProgressAdvancedPercentage() {
        return inProgressAdvancedPercentage;
    }

    public void setInProgressAdvancedPercentage(double inProgressAdvancedPercentage) {
        this.inProgressAdvancedPercentage = inProgressAdvancedPercentage;
    }

    public double getNearCompletionPercentage() {
        return nearCompletionPercentage;
    }

    public void setNearCompletionPercentage(double nearCompletionPercentage) {
        this.nearCompletionPercentage = nearCompletionPercentage;
    }

    public double getCompletedPercentage() {
        return completedPercentage;
    }

    public void setCompletedPercentage(double completedPercentage) {
        this.completedPercentage = completedPercentage;
    }
}
