package com.olp.dto;

/**
 * Response DTO for per-instructor performance metrics across all courses (FR-A22, ADM-029).
 */
public class InstructorPerformanceResponse {

    private Integer instructorId;
    private String instructorName;
    private String instructorEmail;
    private long totalCourses;
    private long publishedCourses;
    private long totalEnrollments;
    private Double completionRate;
    private Double averageRating;
    private long totalReviews;

    public InstructorPerformanceResponse() {
    }

    public InstructorPerformanceResponse(
            Integer instructorId,
            String instructorName,
            String instructorEmail,
            long totalCourses,
            long publishedCourses,
            long totalEnrollments,
            Double completionRate,
            Double averageRating,
            long totalReviews) {
        this.instructorId = instructorId;
        this.instructorName = instructorName;
        this.instructorEmail = instructorEmail;
        this.totalCourses = totalCourses;
        this.publishedCourses = publishedCourses;
        this.totalEnrollments = totalEnrollments;
        this.completionRate = completionRate;
        this.averageRating = averageRating;
        this.totalReviews = totalReviews;
    }

    public Integer getInstructorId() { return instructorId; }
    public void setInstructorId(Integer instructorId) { this.instructorId = instructorId; }
    public String getInstructorName() { return instructorName; }
    public void setInstructorName(String instructorName) { this.instructorName = instructorName; }
    public String getInstructorEmail() { return instructorEmail; }
    public void setInstructorEmail(String instructorEmail) { this.instructorEmail = instructorEmail; }
    public long getTotalCourses() { return totalCourses; }
    public void setTotalCourses(long totalCourses) { this.totalCourses = totalCourses; }
    public long getPublishedCourses() { return publishedCourses; }
    public void setPublishedCourses(long publishedCourses) { this.publishedCourses = publishedCourses; }
    public long getTotalEnrollments() { return totalEnrollments; }
    public void setTotalEnrollments(long totalEnrollments) { this.totalEnrollments = totalEnrollments; }
    public Double getCompletionRate() { return completionRate; }
    public void setCompletionRate(Double completionRate) { this.completionRate = completionRate; }
    public Double getAverageRating() { return averageRating; }
    public void setAverageRating(Double averageRating) { this.averageRating = averageRating; }
    public long getTotalReviews() { return totalReviews; }
    public void setTotalReviews(long totalReviews) { this.totalReviews = totalReviews; }
}