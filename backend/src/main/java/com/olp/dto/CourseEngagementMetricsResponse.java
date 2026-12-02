package com.olp.dto;

import java.util.ArrayList;
import java.util.List;

/**
 * Comprehensive Course Completion and Engagement Metrics Response (FR-I45).
 */
public class CourseEngagementMetricsResponse {

    private Integer courseId;
    private String courseTitle;
    private String filterRange; // "ALL", "7D", "30D", "90D", "1Y", "CUSTOM"
    private String startDate;
    private String endDate;

    // Enrollment & Learner Volume
    private long totalEnrolledStudents;
    private long activeStudentsCount;
    private double activeStudentsRate;
    private long inactiveStudentsCount;

    // Course Completion & Progress
    private long completedStudentsCount;
    private double courseCompletionRate;
    private double averageProgressPercentage;

    // Watch Time
    private long totalWatchTimeSeconds;
    private String totalWatchTimeFormatted;
    private long averageWatchTimePerStudentSeconds;
    private String averageWatchTimePerStudentFormatted;

    // Curriculum Summary
    private int totalCurriculumItemsCount;
    private double averageCompletedLessonsPerStudent;

    // Granular Distributions & Charts
    private ProgressDistributionDto progressDistribution;
    private List<LessonDropOffDto> lessonDropOffList = new ArrayList<>();
    private List<EngagementTrendPointDto> dailyEngagementTrends = new ArrayList<>();

    public CourseEngagementMetricsResponse() {}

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

    public String getFilterRange() {
        return filterRange;
    }

    public void setFilterRange(String filterRange) {
        this.filterRange = filterRange;
    }

    public String getStartDate() {
        return startDate;
    }

    public void setStartDate(String startDate) {
        this.startDate = startDate;
    }

    public String getEndDate() {
        return endDate;
    }

    public void setEndDate(String endDate) {
        this.endDate = endDate;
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

    public double getActiveStudentsRate() {
        return activeStudentsRate;
    }

    public void setActiveStudentsRate(double activeStudentsRate) {
        this.activeStudentsRate = activeStudentsRate;
    }

    public long getInactiveStudentsCount() {
        return inactiveStudentsCount;
    }

    public void setInactiveStudentsCount(long inactiveStudentsCount) {
        this.inactiveStudentsCount = inactiveStudentsCount;
    }

    public long getCompletedStudentsCount() {
        return completedStudentsCount;
    }

    public void setCompletedStudentsCount(long completedStudentsCount) {
        this.completedStudentsCount = completedStudentsCount;
    }

    public double getCourseCompletionRate() {
        return courseCompletionRate;
    }

    public void setCourseCompletionRate(double courseCompletionRate) {
        this.courseCompletionRate = courseCompletionRate;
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

    public long getAverageWatchTimePerStudentSeconds() {
        return averageWatchTimePerStudentSeconds;
    }

    public void setAverageWatchTimePerStudentSeconds(long averageWatchTimePerStudentSeconds) {
        this.averageWatchTimePerStudentSeconds = averageWatchTimePerStudentSeconds;
    }

    public String getAverageWatchTimePerStudentFormatted() {
        return averageWatchTimePerStudentFormatted;
    }

    public void setAverageWatchTimePerStudentFormatted(String averageWatchTimePerStudentFormatted) {
        this.averageWatchTimePerStudentFormatted = averageWatchTimePerStudentFormatted;
    }

    public int getTotalCurriculumItemsCount() {
        return totalCurriculumItemsCount;
    }

    public void setTotalCurriculumItemsCount(int totalCurriculumItemsCount) {
        this.totalCurriculumItemsCount = totalCurriculumItemsCount;
    }

    public double getAverageCompletedLessonsPerStudent() {
        return averageCompletedLessonsPerStudent;
    }

    public void setAverageCompletedLessonsPerStudent(double averageCompletedLessonsPerStudent) {
        this.averageCompletedLessonsPerStudent = averageCompletedLessonsPerStudent;
    }

    public ProgressDistributionDto getProgressDistribution() {
        return progressDistribution;
    }

    public void setProgressDistribution(ProgressDistributionDto progressDistribution) {
        this.progressDistribution = progressDistribution;
    }

    public List<LessonDropOffDto> getLessonDropOffList() {
        return lessonDropOffList;
    }

    public void setLessonDropOffList(List<LessonDropOffDto> lessonDropOffList) {
        this.lessonDropOffList = lessonDropOffList != null ? lessonDropOffList : new ArrayList<>();
    }

    public List<EngagementTrendPointDto> getDailyEngagementTrends() {
        return dailyEngagementTrends;
    }

    public void setDailyEngagementTrends(List<EngagementTrendPointDto> dailyEngagementTrends) {
        this.dailyEngagementTrends = dailyEngagementTrends != null ? dailyEngagementTrends : new ArrayList<>();
    }
}
