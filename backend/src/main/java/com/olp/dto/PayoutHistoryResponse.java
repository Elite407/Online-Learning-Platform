package com.olp.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Step 62 / FR-I49 — Paginated Instructor Payout History & Status dashboard response.
 */
public class PayoutHistoryResponse {

    private Integer instructorId;
    private String instructorName;
    private String currency;
    private String statusFilter;
    private LocalDateTime startDate;
    private LocalDateTime endDate;
    private String search;
    private PayoutStatusSummaryDto summary;
    private List<PayoutHistoryItemDto> payouts;
    private int page;
    private int size;
    private long totalElements;
    private int totalPages;
    private LocalDateTime generatedAt;

    public PayoutHistoryResponse() {}

    public Integer getInstructorId() { return instructorId; }
    public void setInstructorId(Integer instructorId) { this.instructorId = instructorId; }

    public String getInstructorName() { return instructorName; }
    public void setInstructorName(String instructorName) { this.instructorName = instructorName; }

    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }

    public String getStatusFilter() { return statusFilter; }
    public void setStatusFilter(String statusFilter) { this.statusFilter = statusFilter; }

    public LocalDateTime getStartDate() { return startDate; }
    public void setStartDate(LocalDateTime startDate) { this.startDate = startDate; }

    public LocalDateTime getEndDate() { return endDate; }
    public void setEndDate(LocalDateTime endDate) { this.endDate = endDate; }

    public String getSearch() { return search; }
    public void setSearch(String search) { this.search = search; }

    public PayoutStatusSummaryDto getSummary() { return summary; }
    public void setSummary(PayoutStatusSummaryDto summary) { this.summary = summary; }

    public List<PayoutHistoryItemDto> getPayouts() { return payouts; }
    public void setPayouts(List<PayoutHistoryItemDto> payouts) { this.payouts = payouts; }

    public int getPage() { return page; }
    public void setPage(int page) { this.page = page; }

    public int getSize() { return size; }
    public void setSize(int size) { this.size = size; }

    public long getTotalElements() { return totalElements; }
    public void setTotalElements(long totalElements) { this.totalElements = totalElements; }

    public int getTotalPages() { return totalPages; }
    public void setTotalPages(int totalPages) { this.totalPages = totalPages; }

    public LocalDateTime getGeneratedAt() { return generatedAt; }
    public void setGeneratedAt(LocalDateTime generatedAt) { this.generatedAt = generatedAt; }
}
