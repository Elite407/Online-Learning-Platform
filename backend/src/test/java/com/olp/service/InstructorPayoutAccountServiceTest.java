package com.olp.service;

import com.olp.dto.PayoutAccountResponse;
import com.olp.dto.PayoutAccountUpsertRequest;
import com.olp.dto.PayoutAccountVerificationRequest;
import com.olp.entity.InstructorPayoutAccount;
import com.olp.entity.User;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.InstructorPayoutAccountRepository;
import com.olp.repository.UserRepository;
import com.olp.repository.WalletRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InstructorPayoutAccountServiceTest {

    @Mock private InstructorPayoutAccountRepository accountRepository;
    @Mock private UserRepository userRepository;
    @Mock private WalletRepository lockRepository;
    @Mock private PaymentGateway paymentGateway;
    @Mock private PaymentAuditService paymentAuditService;

    private InstructorPayoutAccountService service;
    private User instructor;
    private User otherInstructor;
    private User admin;
    private User student;

    @BeforeEach
    void setUp() {
        service = new InstructorPayoutAccountService(
                accountRepository, userRepository, lockRepository, paymentGateway, paymentAuditService);
        instructor = new User("Ada Lovelace", "ada@olp.test", "hash", "instructor");
        instructor.setId(10);
        otherInstructor = new User("Grace Hopper", "grace@olp.test", "hash", "instructor");
        otherInstructor.setId(11);
        admin = new User("Admin", "admin@olp.test", "hash", "admin");
        admin.setId(1);
        student = new User("Student", "student@olp.test", "hash", "student");
        student.setId(20);
    }

    private PayoutAccountUpsertRequest validBankRequest() {
        PayoutAccountUpsertRequest req = new PayoutAccountUpsertRequest();
        req.setAccountType("bank");
        req.setAccountHolderName("  Ada   Lovelace ");
        req.setAccountNumber("1234 5678 9012");
        req.setIfscCode("hdfc0001234");
        req.setBankName("HDFC Bank");
        req.setPanNumber("abcde1234f");
        req.setGstin("29abcde1234f1z5");
        req.setTaxResidencyCountry("in");
        req.setConsent(true);
        req.setChangeReason("Initial setup");
        return req;
    }

    @Test
    void resolveUser_handlesPrincipalAndEmailFallbackAndRejectsUnauthenticated() {
        TestingAuthenticationToken unauth = new TestingAuthenticationToken("x", "y");
        unauth.setAuthenticated(false);
        assertThrows(AccessDeniedException.class, () -> service.resolveUser(null));
        assertThrows(AccessDeniedException.class, () -> service.resolveUser(unauth));

        assertSame(instructor, service.resolveUser(new UsernamePasswordAuthenticationToken(instructor, null, List.of())));

        when(userRepository.findByEmail("ada@olp.test")).thenReturn(Optional.of(instructor));
        assertSame(instructor, service.resolveUser(new UsernamePasswordAuthenticationToken("ada@olp.test", null, List.of())));

        when(userRepository.findByEmail("missing@olp.test")).thenReturn(Optional.empty());
        assertThrows(AccessDeniedException.class,
                () -> service.resolveUser(new UsernamePasswordAuthenticationToken("missing@olp.test", null, List.of())));
    }

    @Test
    void getCurrentAccountAndStatus_enforceAccessReturnEmptyDefaultsAndMapConfigured() {
        assertThrows(AccessDeniedException.class, () -> service.getCurrentAccount(student, null));
        assertThrows(AccessDeniedException.class, () -> service.getCurrentAccount(instructor, 99));

        when(accountRepository.findByInstructorId(10)).thenReturn(Optional.empty());
        PayoutAccountResponse empty = service.getCurrentAccount(instructor, 10);
        assertFalse(empty.isConfigured());
        assertEquals("NOT_CONFIGURED", empty.getVerificationStatus());
        assertEquals("Ada Lovelace", empty.getInstructorName());
        assertFalse(empty.isEligibleForPayout());

        Map<String, Object> status = service.getAccountStatus(instructor);
        assertEquals(false, status.get("configured"));
        assertEquals("NOT_CONFIGURED", status.get("verificationStatus"));

        // Admin inspecting another instructor when missing fetches name from UserRepository
        when(accountRepository.findByInstructorId(11)).thenReturn(Optional.empty());
        when(userRepository.findById(11)).thenReturn(Optional.of(otherInstructor));
        assertEquals("Grace Hopper", service.getCurrentAccount(admin, 11).getInstructorName());

        when(accountRepository.findByInstructorId(99)).thenReturn(Optional.empty());
        when(userRepository.findById(99)).thenReturn(Optional.empty());
        assertEquals("Instructor #99", service.getCurrentAccount(admin, 99).getInstructorName());
    }

    @Test
    void upsertPayoutAccount_createsBankAndUpiAccountsEnforcesOwnNameAndReverifiesOnChange() {
        assertThrows(AccessDeniedException.class, () -> service.upsertPayoutAccount(admin, validBankRequest()));

        PayoutAccountUpsertRequest noConsent = validBankRequest();
        noConsent.setConsent(false);
        assertThrows(IllegalArgumentException.class, () -> service.upsertPayoutAccount(instructor, noConsent));

        PayoutAccountUpsertRequest wrongName = validBankRequest();
        wrongName.setAccountHolderName("Someone Else");
        assertThrows(IllegalArgumentException.class, () -> service.upsertPayoutAccount(instructor, wrongName));

        PayoutAccountUpsertRequest badPan = validBankRequest();
        badPan.setPanNumber("INVALID");
        assertThrows(IllegalArgumentException.class, () -> service.upsertPayoutAccount(instructor, badPan));

        PayoutAccountUpsertRequest badGstin = validBankRequest();
        badGstin.setGstin("BADGSTIN");
        assertThrows(IllegalArgumentException.class, () -> service.upsertPayoutAccount(instructor, badGstin));

        PayoutAccountUpsertRequest badCountry = validBankRequest();
        badCountry.setTaxResidencyCountry("INDIA");
        assertThrows(IllegalArgumentException.class, () -> service.upsertPayoutAccount(instructor, badCountry));

        PayoutAccountUpsertRequest badIfsc = validBankRequest();
        badIfsc.setIfscCode("BADIFSC");
        assertThrows(IllegalArgumentException.class, () -> service.upsertPayoutAccount(instructor, badIfsc));

        PayoutAccountUpsertRequest badBankAcct = validBankRequest();
        badBankAcct.setAccountNumber("12345");
        assertThrows(IllegalArgumentException.class, () -> service.upsertPayoutAccount(instructor, badBankAcct));

        when(paymentGateway.linkBankAccount(any(), eq("Ada   Lovelace"))).thenReturn("acct_tok_bank1");
        when(accountRepository.findByInstructorId(10)).thenReturn(Optional.empty());
        when(accountRepository.save(any())).thenAnswer(inv -> {
            InstructorPayoutAccount a = inv.getArgument(0);
            a.setId(77);
            return a;
        });

        PayoutAccountResponse created = service.upsertPayoutAccount(instructor, validBankRequest());
        assertTrue(created.isConfigured());
        assertEquals("BANK", created.getAccountType());
        assertEquals("•••• 9012", created.getMaskedAccount());
        assertEquals("HDFC0001234", created.getIfscCode());
        assertEquals("AB•••••34F", created.getMaskedPan());
        assertEquals("PENDING", created.getVerificationStatus());
        assertEquals(1, created.getVerificationVersion());
        assertTrue(created.isGatewayTokenized());
        verify(lockRepository).lockStudent(10);
        verify(paymentAuditService).record(startsWith("payout-acct-"), eq("payout.account.submitted"), any());

        // Resubmitting identical details retains existing entity & returns short-circuit message
        ArgumentCaptor<InstructorPayoutAccount> savedCap = ArgumentCaptor.forClass(InstructorPayoutAccount.class);
        verify(accountRepository).save(savedCap.capture());
        InstructorPayoutAccount persisted = savedCap.getValue();
        persisted.setVerificationStatus("VERIFIED");
        when(accountRepository.findByInstructorId(10)).thenReturn(Optional.of(persisted));

        PayoutAccountResponse unchanged = service.upsertPayoutAccount(instructor, validBankRequest());
        assertTrue(unchanged.getMessage().contains("No changes detected"));
        verify(accountRepository, times(1)).save(any());

        // Updating VERIFIED account to UPI triggers REVERIFICATION_REQUIRED and increments version
        PayoutAccountUpsertRequest upi = new PayoutAccountUpsertRequest();
        upi.setAccountType("UPI");
        upi.setAccountHolderName("Ada Lovelace");
        upi.setUpiId("ada.pay@okhdfcbank");
        upi.setPanNumber("ABCDE1234F");
        upi.setConsent(true);
        when(paymentGateway.createMethodToken("upi")).thenReturn("simtok_deadbeef");

        PayoutAccountResponse reverified = service.upsertPayoutAccount(instructor, upi);
        assertEquals("UPI", reverified.getAccountType());
        assertEquals("ad•••@okhdfcbank", reverified.getMaskedAccount());
        assertEquals("@okhdfcbank", reverified.getUpiProvider());
        assertEquals("REVERIFICATION_REQUIRED", reverified.getVerificationStatus());
        assertEquals(2, reverified.getVerificationVersion());
        assertTrue(reverified.isReverificationRequired());
        verify(paymentAuditService).record(startsWith("payout-acct-"), eq("payout.account.reverification_required"), any());
    }

    @Test
    void verifyAccountAndPrePayoutGate_enforceAdminVersionCheckNameMatchAndStatuses() {
        InstructorPayoutAccount pending = new InstructorPayoutAccount();
        pending.setId(5);
        pending.setInstructor(instructor);
        pending.setAccountType("BANK");
        pending.setAccountHolderName("Ada Lovelace");
        pending.setMaskedAccount("•••• 9012");
        pending.setMaskedPan("AB•••••34F");
        pending.setConsentGiven(true);
        pending.setVerificationVersion(2);
        pending.setVerificationStatus("PENDING");

        when(accountRepository.findByVerificationStatusInOrderByUpdatedAtAsc(List.of("PENDING", "REVERIFICATION_REQUIRED")))
                .thenReturn(List.of(pending));
        assertThrows(AccessDeniedException.class, () -> service.listPendingVerifications(instructor));
        assertEquals(1, service.listPendingVerifications(admin).size());

        PayoutAccountVerificationRequest badReason = new PayoutAccountVerificationRequest();
        badReason.setReason("ok");
        assertThrows(IllegalArgumentException.class, () -> service.verifyAccount(admin, 10, badReason));
        assertThrows(IllegalArgumentException.class, () -> service.verifyAccount(admin, 0, badReason));

        when(accountRepository.findByInstructorId(10)).thenReturn(Optional.of(pending));
        when(accountRepository.findByInstructorId(999)).thenReturn(Optional.empty());
        PayoutAccountVerificationRequest stale = new PayoutAccountVerificationRequest();
        stale.setApproved(true);
        stale.setIdentityChecked(true);
        stale.setNameVerified(true);
        stale.setReason("Looks fine to approve");
        assertThrows(ResourceNotFoundException.class, () -> service.verifyAccount(admin, 999, stale));

        stale.setExpectedVersion(1);
        assertThrows(IllegalStateException.class, () -> service.verifyAccount(admin, 10, stale));

        PayoutAccountVerificationRequest unchecked = new PayoutAccountVerificationRequest();
        unchecked.setApproved(true);
        unchecked.setIdentityChecked(true);
        unchecked.setNameVerified(false);
        unchecked.setReason("Missing name check");
        assertThrows(IllegalArgumentException.class, () -> service.verifyAccount(admin, 10, unchecked));

        // Rejection path
        PayoutAccountVerificationRequest reject = new PayoutAccountVerificationRequest();
        reject.setApproved(false);
        reject.setExpectedVersion(2);
        reject.setReason("PAN photocopy blurry");
        when(accountRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        PayoutAccountResponse rejectedResp = service.verifyAccount(admin, 10, reject);
        assertEquals("REJECTED", rejectedResp.getVerificationStatus());
        assertEquals("PAN photocopy blurry", rejectedResp.getRejectionReason());
        assertFalse(rejectedResp.isEligibleForPayout());

        // Gate blocks non-verified account
        assertThrows(IllegalStateException.class, () -> service.findAndEnforceVerifiedAccountForPayout(instructor));

        // Approval path enables payout gate
        PayoutAccountVerificationRequest approve = new PayoutAccountVerificationRequest();
        approve.setApproved(true);
        approve.setIdentityChecked(true);
        approve.setNameVerified(true);
        approve.setExpectedVersion(2);
        approve.setReason("Verified PAN and bank name");
        PayoutAccountResponse approvedResp = service.verifyAccount(admin, 10, approve);
        assertEquals("VERIFIED", approvedResp.getVerificationStatus());
        assertTrue(approvedResp.isEligibleForPayout());
        assertEquals("Admin", approvedResp.getVerifiedByName());

        assertTrue(service.findAndEnforceVerifiedAccountForPayout(instructor).isPresent());

        // Name mismatch detected at payout gate throws IllegalStateException
        User renamed = new User("Different Name", "ada@olp.test", "hash", "instructor");
        renamed.setId(10);
        assertThrows(IllegalStateException.class, () -> service.findAndEnforceVerifiedAccountForPayout(renamed));

        assertEquals(Optional.empty(), service.findAndEnforceVerifiedAccountForPayout(null));
        assertEquals(Optional.empty(), service.findByInstructorId(null));
        assertTrue(service.findByInstructorId(10).isPresent());
    }
}
