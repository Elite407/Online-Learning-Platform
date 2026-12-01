package com.olp.dto;

/**
 * Summary of course engagement and completion for instructor dashboard comparison (FR-I45).
 */
public class InstructorCourseEngagementSummaryDto {

    private Integer courseId;
    private String courseTitle;
    private long totalEnrolledStudents;
    private long activeStudentsCount;
    private double completionRate;
    private double averageProgressPercentage;
    private long totalWatchTimeSeconds;
    private String totalWatchTimeFormatted;

    public InstructorCourseEngagementSummaryDto() {}

    public InstructorCourseEngagementSummaryDto(Integer courseId, String courseTitle,
                                                long totalEnrolledStudents, long activeStudentsCount,
                                                double completionRate, double averageProgressPercentage,
                                                long totalWatchTimeSeconds, String totalWatchTimeFormatted) {
        this.courseId = courseId;
        this.courseTitle = courseTitle;
        this.totalEnrolledStudents = totalEnrolledStudents;
        this.activeStudentsCount = activeStudentsCount;
        this.completionRate = completionRate;
        this.averageProgressPercentage = averageProgressPercentage;
        this.totalWatchTimeSeconds = totalWatchTimeSeconds;
        this.totalWatchTimeFormatted = totalWatchTimeFormatted;
    }

    public Integer getCourseId() {
        return courseId;
    }

    public void setCourseId(Integer courseId) {
        this.courseId = courseId;
    }

    public String getCourseTitle() {
        return courseTitle;
    }

    public void setCourseTitle(String courseTitle) {
        this.courseTitle = courseTitle;
    }

    public long getTotalEnrolledStudents() {
        return totalEnrolledStudents;
    }

    public void setTotalEnrolledStudents(long totalEnrolledStudents) {
        this.totalEnrolledStudents = totalEnrolledStudents;
    }

    public long getActiveStudentsCount() {
        return activeStudentsCount;
    }

    public void setActiveStudentsCount(long activeStudentsCount) {
        this.activeStudentsCount = activeStudentsCount;
    }

    public double getCompletionRate() {
        return completionRate;
    }

    public void setCompletionRate(double completionRate) {
        this.completionRate = completionRate;
    }

    public double getAverageProgressPercentage() {
        return averageProgressPercentage;
    }

    public void setAverageProgressPercentage(double averageProgressPercentage) {
        this.averageProgressPercentage = averageProgressPercentage;
    }

    public long getTotalWatchTimeSeconds() {
        return totalWatchTimeSeconds;
    }

    public void setTotalWatchTimeSeconds(long totalWatchTimeSeconds) {
        this.totalWatchTimeSeconds = totalWatchTimeSeconds;
    }

    public String getTotalWatchTimeFormatted() {
        return totalWatchTimeFormatted;
    }

    public void setTotalWatchTimeFormatted(String totalWatchTimeFormatted) {
        this.totalWatchTimeFormatted = totalWatchTimeFormatted;
    }
}
