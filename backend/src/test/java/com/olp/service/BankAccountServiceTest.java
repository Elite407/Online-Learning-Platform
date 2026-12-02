package com.olp.service;

import com.olp.dto.BankPayoutRequest;
import com.olp.entity.User;
import com.olp.repository.WalletRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BankAccountServiceTest {

    @Mock private PaymentAuditService audit;
    @Mock private WalletRepository locks;
    @Mock private PaymentGateway gateway;

    private BankAccountService service;
    private User instructor;
    private User admin;
    private User student;

    @BeforeEach
    void setUp() {
        service = new BankAccountService(audit, locks, gateway);
        instructor = new User("Ada Lovelace", "ada@olp.test", "hash", "instructor");
        instructor.setId(5);
        admin = new User("Admin", "admin@olp.test", "hash", "admin");
        admin.setId(1);
        student = new User("Student", "s@olp.test", "hash", "student");
        student.setId(9);
    }

    @Test
    void currentAndSave_enforceRoleConsentOwnNameAndHideGatewayToken() {
        assertThrows(AccessDeniedException.class, () -> service.current(student));
        when(audit.list("bank.account")).thenReturn(List.of());
        assertEquals("not_configured", service.current(instructor).get("status"));

        BankPayoutRequest req = new BankPayoutRequest("1234567890", "HDFC0001234", "HDFC Bank");
        assertThrows(AccessDeniedException.class, () -> service.save(student, req, "Ada Lovelace", true));
        assertThrows(IllegalArgumentException.class, () -> service.save(instructor, null, "Ada Lovelace", true));
        assertThrows(IllegalArgumentException.class, () -> service.save(instructor, req, "Ada Lovelace", false));
        assertThrows(IllegalArgumentException.class, () -> service.save(instructor, req, "Wrong Name", true));

        when(gateway.linkBankAccount(req, "  Ada   Lovelace ")).thenReturn("tok_bank_123");
        Map<String, Object> saved = service.save(instructor, req, "  Ada   Lovelace ", true);
        assertEquals("pending", saved.get("status"));
        assertEquals("•••• 7890", saved.get("account"));
        assertFalse(saved.containsKey("providerAccountToken"));
        verify(locks).lockStudent(5);
        verify(audit).record(startsWith("bank_"), eq("bank.account"), any());
    }

    @Test
    void pendingDecideAndRequireVerified_enforceDecisionRulesAndOverlayLatestStatus() {
        String id1 = "bank_" + UUID.randomUUID();
        String id2 = "bank_" + UUID.randomUUID();

        Map<String, Object> acct1 = Map.of("id", id1, "instructorId", 5, "providerAccountToken", "tok_1", "status", "pending");
        Map<String, Object> acct2 = Map.of("id", id2, "instructorId", 6, "providerAccountToken", "tok_2", "status", "pending");

        when(audit.list("bank.account")).thenReturn(List.of(acct1, acct2));
        when(audit.exists("bank-decision-" + id1)).thenReturn(false);
        when(audit.exists("bank-decision-" + id2)).thenReturn(true);
        when(audit.get("bank-decision-" + id2)).thenReturn(Map.of("status", "verified"));

        assertThrows(AccessDeniedException.class, () -> service.pending(instructor));
        List<Map<String, Object>> pendingList = service.pending(admin);
        assertEquals(1, pendingList.size());
        assertEquals(id1, pendingList.get(0).get("id"));
        assertFalse(pendingList.get(0).containsKey("providerAccountToken"));

        assertThrows(IllegalStateException.class, () -> service.requireVerified(instructor));

        assertThrows(AccessDeniedException.class, () -> service.decide(instructor, 5, id1, true, true, "OK reason"));
        assertThrows(IllegalArgumentException.class, () -> service.decide(admin, 5, "bad-id", true, true, "OK reason"));
        assertThrows(IllegalArgumentException.class, () -> service.decide(admin, 5, id1, true, false, "Missing check"));
        assertThrows(IllegalStateException.class, () -> service.decide(admin, 5, id2, true, true, "Stale id"));

        Map<String, Object> decision = service.decide(admin, 5, id1, true, true, "  Name & PAN checked ");
        assertEquals("verified", decision.get("status"));
        assertEquals("Name & PAN checked", decision.get("reason"));
        verify(audit).record(eq("bank-decision-" + id1), eq("bank.decision"), eq(decision));

        when(audit.exists("bank-decision-" + id1)).thenReturn(true);
        assertThrows(IllegalStateException.class, () -> service.decide(admin, 5, id1, false, false, "Duplicate"));

        when(audit.get("bank-decision-" + id1)).thenReturn(Map.of("status", "verified"));
        Map<String, Object> verified = service.requireVerified(instructor);
        assertEquals("verified", verified.get("status"));
        assertEquals("tok_1", verified.get("providerAccountToken"));
    }
}
