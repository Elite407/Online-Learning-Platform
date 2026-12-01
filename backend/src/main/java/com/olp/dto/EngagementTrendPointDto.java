package com.olp.dto;

/**
 * Data point for engagement trends over time (FR-I45).
 * Enables charting active students, lesson completions, and watch time daily/weekly.
 */
public class EngagementTrendPointDto {

    private String date; // YYYY-MM-DD
    private int activeStudentsCount;
    private int completedLessonsCount;
    private long watchTimeSeconds;
    private double watchTimeMinutes;

    public EngagementTrendPointDto() {}

    public EngagementTrendPointDto(String date, int activeStudentsCount, int completedLessonsCount, long watchTimeSeconds) {
        this.date = date;
        this.activeStudentsCount = activeStudentsCount;
        this.completedLessonsCount = completedLessonsCount;
        this.watchTimeSeconds = watchTimeSeconds;
        this.watchTimeMinutes = Math.round((watchTimeSeconds / 60.0) * 10.0) / 10.0;
    }

    public String getDate() {
        return date;
    }

    public void setDate(String date) {
        this.date = date;
    }

    public int getActiveStudentsCount() {
        return activeStudentsCount;
    }

    public void setActiveStudentsCount(int activeStudentsCount) {
        this.activeStudentsCount = activeStudentsCount;
    }

    public int getCompletedLessonsCount() {
        return completedLessonsCount;
    }

    public void setCompletedLessonsCount(int completedLessonsCount) {
        this.completedLessonsCount = completedLessonsCount;
    }

    public long getWatchTimeSeconds() {
        return watchTimeSeconds;
    }

    public void setWatchTimeSeconds(long watchTimeSeconds) {
        this.watchTimeSeconds = watchTimeSeconds;
        this.watchTimeMinutes = Math.round((watchTimeSeconds / 60.0) * 10.0) / 10.0;
    }

    public double getWatchTimeMinutes() {
        return watchTimeMinutes;
    }

    public void setWatchTimeMinutes(double watchTimeMinutes) {
        this.watchTimeMinutes = watchTimeMinutes;
    }
}
