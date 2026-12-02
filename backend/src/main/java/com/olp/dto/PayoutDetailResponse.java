package com.olp.dto;

import java.util.List;

/**
 * Step 62 / FR-I49 — Detailed single payout record with webhook & dispute status timeline.
 */
public class PayoutDetailResponse {

    private PayoutHistoryItemDto payout;
    private List<PayoutStatusTimelineEventDto> timeline;

    public PayoutDetailResponse() {}

    public PayoutDetailResponse(PayoutHistoryItemDto payout, List<PayoutStatusTimelineEventDto> timeline) {
        this.payout = payout;
        this.timeline = timeline;
    }

    public PayoutHistoryItemDto getPayout() { return payout; }
    public void setPayout(PayoutHistoryItemDto payout) { this.payout = payout; }

    public List<PayoutStatusTimelineEventDto> getTimeline() { return timeline; }
    public void setTimeline(List<PayoutStatusTimelineEventDto> timeline) { this.timeline = timeline; }
}
