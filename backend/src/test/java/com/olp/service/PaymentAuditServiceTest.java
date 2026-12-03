package com.olp.service;

import com.olp.dto.PaymentSimulationDtos.RefundQueueResponse;
import com.olp.entity.WebhookEvent;
import com.olp.repository.WebhookEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentAuditServiceTest {

    @Mock
    private WebhookEventRepository events;

    private PaymentAuditService service;

    @BeforeEach
    void setUp() {
        service = new PaymentAuditService(events);
    }

    @Test
    void recordListGetAndExists_handleIdempotencyAndJsonDecoding() {
        when(events.existsByEventId("ev-1")).thenReturn(true);
        service.record("ev-1", "test.ev", Map.of("k", "v"));
        verify(events, never()).save(any());

        when(events.existsByEventId("ev-2")).thenReturn(false);
        service.record("ev-2", "test.ev", Map.of("k", 42));
        verify(events).save(argThat(we -> "ev-2".equals(we.getEventId())
                && "test.ev".equals(we.getEventType())
                && we.getPayload().contains("\"k\":42")));

        WebhookEvent ev = new WebhookEvent("ev-2", "test.ev", "{\"k\":42}");
        when(events.findByEventType("test.ev")).thenReturn(List.of(ev));
        List<Map<String, Object>> listed = service.list("test.ev");
        assertEquals(1, listed.size());
        assertEquals("ev-2", listed.get(0).get("eventId"));
        assertEquals(42, listed.get(0).get("k"));

        when(events.findByEventId("ev-2")).thenReturn(Optional.of(ev));
        assertEquals(42, service.get("ev-2").get("k"));

        when(events.findByEventId("missing")).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> service.get("missing"));

        WebhookEvent corrupt = new WebhookEvent("bad", "test.ev", "{broken");
        when(events.findByEventId("bad")).thenReturn(Optional.of(corrupt));
        assertThrows(IllegalStateException.class, () -> service.get("bad"));

        assertTrue(service.exists("ev-1"));
    }

    @Test
    void refundQueue_decodesPendingAndDecidedRows() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 1, 10, 0);
        WebhookEventRepository.RefundQueueRow pendingRow = mock(WebhookEventRepository.RefundQueueRow.class);
        when(pendingRow.getEventId()).thenReturn("exception-OLP-1");
        when(pendingRow.getRequestPayload()).thenReturn("{\"orderId\":\"OLP-1\",\"reason\":\"Medical\"}");
        when(pendingRow.getRequestedAt()).thenReturn(now);
        when(pendingRow.getDecisionPayload()).thenReturn(null);
        when(pendingRow.getStudentName()).thenReturn("Alice");
        when(pendingRow.getStudentEmail()).thenReturn("alice@olp.com");
        when(pendingRow.getCourseTitle()).thenReturn("Algorithms");

        WebhookEventRepository.RefundQueueRow decidedRow = mock(WebhookEventRepository.RefundQueueRow.class);
        when(decidedRow.getEventId()).thenReturn("exception-OLP-2");
        when(decidedRow.getRequestPayload()).thenReturn("{\"orderId\":\"OLP-2\"}");
        when(decidedRow.getRequestedAt()).thenReturn(now.minusHours(1));
        when(decidedRow.getDecisionPayload()).thenReturn("{\"decision\":\"approved\"}");
        when(decidedRow.getDecidedAt()).thenReturn(now);
        when(decidedRow.getStudentName()).thenReturn("Bob");
        when(decidedRow.getStudentEmail()).thenReturn("bob@olp.com");
        when(decidedRow.getCourseTitle()).thenReturn("Databases");

        WebhookEventRepository.RefundQueueStats stats = mock(WebhookEventRepository.RefundQueueStats.class);
        when(stats.getPendingCount()).thenReturn(1L);
        when(stats.getOldestPendingAt()).thenReturn(now);

        when(events.findRefundQueue("all", "", PageRequest.of(0, 10)))
                .thenReturn(new PageImpl<>(List.of(pendingRow, decidedRow)));
        when(events.getRefundQueueStats()).thenReturn(stats);

        RefundQueueResponse resp = service.refundQueue("all", "", 0, 10);
        assertEquals(2, resp.content().size());
        assertEquals("pending", resp.content().get(0).get("status"));
        assertEquals("approved", resp.content().get(1).get("status"));
        assertNotNull(resp.content().get(1).get("decisionRecord"));
        assertEquals(1L, resp.pendingCount());
        assertEquals(now, resp.oldestPendingAt());
    }
}
