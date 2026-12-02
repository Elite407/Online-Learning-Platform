package com.olp.dto;

import java.time.LocalDateTime;

/**
 * Step 62 / FR-I49 — Individual webhook / audit timeline event for a payout.
 */
public class PayoutStatusTimelineEventDto {

    private String eventId;
    private String eventType;
    private String mappedStatus;
    private String detail;
    private LocalDateTime occurredAt;

    public PayoutStatusTimelineEventDto() {}

    public PayoutStatusTimelineEventDto(String eventId, String eventType, String mappedStatus,
                                        String detail, LocalDateTime occurredAt) {
        this.eventId = eventId;
        this.eventType = eventType;
        this.mappedStatus = mappedStatus;
        this.detail = detail;
        this.occurredAt = occurredAt;
    }

    public String getEventId() { return eventId; }
    public void setEventId(String eventId) { this.eventId = eventId; }

    public String getEventType() { return eventType; }
    public void setEventType(String eventType) { this.eventType = eventType; }

    public String getMappedStatus() { return mappedStatus; }
    public void setMappedStatus(String mappedStatus) { this.mappedStatus = mappedStatus; }

    public String getDetail() { return detail; }
    public void setDetail(String detail) { this.detail = detail; }

    public LocalDateTime getOccurredAt() { return occurredAt; }
    public void setOccurredAt(LocalDateTime occurredAt) { this.occurredAt = occurredAt; }
}
