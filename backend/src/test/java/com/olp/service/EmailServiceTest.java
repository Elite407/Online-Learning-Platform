package com.olp.service;

import com.olp.entity.AssociationRequestStatus;
import jakarta.mail.Address;
import jakarta.mail.MessagingException;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailServiceTest {

    @Mock
    private JavaMailSender mailSender;

    @Mock
    private BrevoEmailClient brevoEmailClient;

    private EmailService emailService;

    @BeforeEach
    void setUp() {
        emailService = new EmailService(mailSender);
        ReflectionTestUtils.setField(emailService, "senderEmail", "noreply@focotech.com");
        ReflectionTestUtils.setField(emailService, "brevoEmailClient", brevoEmailClient);
    }

    @Test
    void invoiceUsesBrevoApiWithAttachmentAndNoSmtpCredentials() {
        ReflectionTestUtils.setField(emailService, "senderEmail", "");
        when(brevoEmailClient.isConfigured()).thenReturn(true);
        emailService.sendPaymentSuccessEmail("student@example.com", "Student", "Java",
                "ORDER-1", "PAY-1", "INV-1", new BigDecimal("118.00"), null, "<html>Receipt</html>");
        verify(brevoEmailClient).sendHtmlWithAttachment(eq("student@example.com"), eq("Student"),
                eq("Payment Confirmed: Enrollment in Java"), contains("118.00"),
                eq("Tax-Invoice-INV-1.html"), eq("<html>Receipt</html>"));
        verifyNoInteractions(mailSender);
    }

    @Test
    void invoiceWithoutBrevoDoesNotFallBackToSmtp() {
        emailService.sendPaymentSuccessEmail("student@example.com", "Student", "Java",
                "ORDER-1", "PAY-1", "INV-1", BigDecimal.TEN, null);
        verify(brevoEmailClient, never()).sendHtmlWithAttachment(anyString(), anyString(), anyString(), anyString(), anyString(), anyString());
        verifyNoInteractions(mailSender);
    }

    @Test
    void invoiceApiFailureDoesNotUndoPurchaseOrRetryViaSmtp() {
        when(brevoEmailClient.isConfigured()).thenReturn(true);
        doThrow(new com.olp.exception.MailDeliveryException("Provider rejected request", true))
                .when(brevoEmailClient).sendHtmlWithAttachment(anyString(), anyString(), anyString(), anyString(), anyString(), anyString());
        assertDoesNotThrow(() -> emailService.sendPaymentSuccessEmail("student@example.com", "Student", "Java",
                "ORDER-1", "PAY-1", "INV-1", BigDecimal.TEN, null));
        verifyNoInteractions(mailSender);
    }

    @Test
    void invoiceFallbackUsesTheSharedSelfContainedReceipt() {
        when(brevoEmailClient.isConfigured()).thenReturn(true);
        emailService.sendPaymentSuccessEmail("student@example.com", "Student", "Java",
                "ORDER-1", "PAY-1", "INV-1", BigDecimal.ZERO, null);
        ArgumentCaptor<String> attachment = ArgumentCaptor.forClass(String.class);
        verify(brevoEmailClient).sendHtmlWithAttachment(anyString(), anyString(), anyString(), anyString(),
                eq("Tax-Invoice-INV-1.html"), attachment.capture());
        assertTrue(attachment.getValue().contains("YOUR COURSE RECEIPT"));
        assertTrue(attachment.getValue().contains("₹0.00"));
        assertTrue(attachment.getValue().contains("downloadReceiptFile"));
        verifyNoInteractions(mailSender);
    }

    @Test
    void otpTemplateEscapesRecipientAndRetainsCodeAndExpiry() {
        String html = TransactionalEmailTemplates.otp("student@example.com", "<script>alert(1)</script>",
                "123456", "Password Reset", 10);
        assertFalse(html.contains("<script>"));
        assertTrue(html.contains("&lt;script&gt;"));
        assertTrue(html.contains("123456"));
        assertTrue(html.contains("Valid for 10 minutes"));
    }

    @Test
    void invoiceTemplatePreservesZeroAmountAndEscapesCourseTitle() {
        String html = TransactionalEmailTemplates.payment("Student", "student@example.com", "<b>Java</b>",
                "INV-1", "PAY-1", "ORDER-1", BigDecimal.ZERO, new BigDecimal("1.18"), "03 Dec 2026");
        assertTrue(html.contains("&lt;b&gt;Java&lt;/b&gt;"));
        assertFalse(html.contains("<b>Java</b>"));
        assertTrue(html.contains("&#8377;0.00"));
        assertFalse(html.contains("499.00"));
    }

    @Test
    void testSendOtpEmail_ConfiguredHttpsProvider_AvoidsBlockedSmtpPort() {
        when(brevoEmailClient.isConfigured()).thenReturn(true);

        emailService.sendOtpEmail("user@example.com", "Alice", "123456", "Password Reset", 10);

        verify(brevoEmailClient).sendHtml(
                eq("user@example.com"), eq("Alice"),
                eq("Focotech Verification Code: 123456"), contains("123456"));
        verifyNoInteractions(mailSender);
    }

    private static String htmlOf(Part part) throws Exception {
        Object content = part.getContent();
        if (content instanceof String text) {
            return text;
        }
        if (content instanceof Multipart multipart) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < multipart.getCount(); i++) {
                sb.append(htmlOf(multipart.getBodyPart(i)));
            }
            return sb.toString();
        }
        return "";
    }

    @Test
    void testSendOtpEmail_BlankSenderConfiguration_SkipsSendingSilently() {
        ReflectionTestUtils.setField(emailService, "senderEmail", "");

        assertDoesNotThrow(() -> emailService.sendOtpEmail("user@example.com", "Alice", "123456", "Login", 10));

        verifyNoInteractions(mailSender);
    }

    @Test
    void testSendOtpEmail_NullSenderConfiguration_SkipsSendingSilently() {
        ReflectionTestUtils.setField(emailService, "senderEmail", null);

        assertDoesNotThrow(() -> emailService.sendOtpEmail("user@example.com", "Alice", "123456", "Login", 10));

        verifyNoInteractions(mailSender);
    }

    @Test
    void testSendOtpEmail_Success_BuildsAndSendsMessageWithOtpSubjectAndRecipient() throws Exception {
        MimeMessage message = new MimeMessage((Session) null);
        when(mailSender.createMimeMessage()).thenReturn(message);

        emailService.sendOtpEmail("user@example.com", "Alice", "123456", "Password Reset", 10);

        verify(mailSender).send(message);
        assertEquals("Focotech Verification Code: 123456", message.getSubject());
        Address[] recipients = message.getAllRecipients();
        assertEquals(1, recipients.length);
        assertEquals("user@example.com", recipients[0].toString());
        assertTrue(message.getFrom()[0].toString().contains("noreply@focotech.com"));
    }

    @Test
    void testSendOtpEmail_HtmlBodyContainsOtpNamePurposeAndExpiry() throws Exception {
        MimeMessage message = new MimeMessage((Session) null);
        when(mailSender.createMimeMessage()).thenReturn(message);

        emailService.sendOtpEmail("user@example.com", "  Alice  ", "654321", "Password Reset", 15);

        String html = htmlOf(message);
        assertTrue(html.contains("654321"));
        assertTrue(html.contains(">Alice</strong>"));
        assertTrue(html.contains("Password Reset"));
        assertTrue(html.contains("Valid for 15 minutes"));
    }

    @Test
    void testSendOtpEmail_BlankName_GreetsWithEmailAddress() throws Exception {
        MimeMessage message = new MimeMessage((Session) null);
        when(mailSender.createMimeMessage()).thenReturn(message);

        emailService.sendOtpEmail("user@example.com", "   ", "111222", "Login", 10);

        assertTrue(htmlOf(message).contains(">user@example.com</strong>"));
    }

    @Test
    void testSendOtpEmail_NullName_GreetsWithEmailAddress() throws Exception {
        MimeMessage message = new MimeMessage((Session) null);
        when(mailSender.createMimeMessage()).thenReturn(message);

        emailService.sendOtpEmail("user@example.com", null, "111222", "Login", 10);

        assertTrue(htmlOf(message).contains(">user@example.com</strong>"));
    }

    @Test
    void testSendOtpEmail_SmtpRejection_IsReportedAsInvalidAddress() throws Exception {
        MimeMessage message = new MimeMessage((Session) null);
        when(mailSender.createMimeMessage()).thenReturn(message);
        doThrow(new MailSendException("550 mailbox unavailable")).when(mailSender).send(any(MimeMessage.class));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> emailService.sendOtpEmail("nobody@example.com", "Alice", "123456", "Login", 10));

        assertTrue(ex.getMessage().contains("rejected by the mail server"));
    }

    @Test
    void testSendOtpEmail_UnexpectedFailureWhileSending_IsWrappedWithOriginalMessage() throws Exception {
        MimeMessage message = new MimeMessage((Session) null);
        when(mailSender.createMimeMessage()).thenReturn(message);
        doThrow(new RuntimeException("connection reset")).when(mailSender).send(any(MimeMessage.class));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> emailService.sendOtpEmail("user@example.com", "Alice", "123456", "Login", 10));

        assertEquals("Email delivery failed: connection reset", ex.getMessage());
    }

    @Test
    void testSendOtpEmail_CreateMimeMessageFails_IsWrappedAsDeliveryFailure() {
        when(mailSender.createMimeMessage()).thenThrow(new IllegalStateException("mail session unavailable"));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> emailService.sendOtpEmail("user@example.com", "Alice", "123456", "Login", 10));

        assertTrue(ex.getMessage().contains("Email delivery failed"));
        assertTrue(ex.getMessage().contains("mail session unavailable"));
    }

    @Test
    void testSendOtpEmail_MessagingExceptionWhileFormatting_IsReportedAsFormatFailure() throws Exception {
        MimeMessage brokenMessage = mock(MimeMessage.class);
        doThrow(new MessagingException("bad header")).when(brokenMessage).setFrom(any(Address.class));
        when(mailSender.createMimeMessage()).thenReturn(brokenMessage);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> emailService.sendOtpEmail("user@example.com", "Alice", "123456", "Login", 10));

        assertTrue(ex.getMessage().contains("Failed to format or send email to user@example.com"));
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void testSendCourseAssociationDecisionEmail_Approved_SendsNotification() throws Exception {
        MimeMessage message = new MimeMessage((Session) null);
        when(mailSender.createMimeMessage()).thenReturn(message);

        emailService.sendCourseAssociationDecisionEmail(
                "inst@olp.com", "Prof. James", "Databases 101",
                AssociationRequestStatus.APPROVED, "Welcome to the teaching team!");

        verify(mailSender).send(message);
        assertEquals("Course Association Request Approved: Databases 101", message.getSubject());
        String html = htmlOf(message);
        assertTrue(html.contains("Prof. James"));
        assertTrue(html.contains("Databases 101"));
        assertTrue(html.contains("Approved"));
        assertTrue(html.contains("Welcome to the teaching team!"));
    }

    @Test
    void testSendCourseAssociationDecisionEmail_BlankSender_SkipsSilently() {
        ReflectionTestUtils.setField(emailService, "senderEmail", "");

        assertDoesNotThrow(() -> emailService.sendCourseAssociationDecisionEmail(
                "inst@olp.com", "Prof. James", "Databases 101",
                AssociationRequestStatus.REJECTED, "Full team"));

        verifyNoInteractions(mailSender);
    }

    @Test
    void testSendOtpEmail_FailOnUnconfigured_ThrowsMailDeliveryException() {
        ReflectionTestUtils.setField(emailService, "senderEmail", "");
        emailService.setFailOnUnconfigured(true);

        com.olp.exception.MailDeliveryException ex = assertThrows(
                com.olp.exception.MailDeliveryException.class,
                () -> emailService.sendOtpEmail("user@example.com", "Alice", "123456", "Login", 10)
        );
        assertFalse(ex.isSmtpConfigured());
        assertTrue(ex.getMessage().contains("not configured"));
    }

    @Test
    void testSendPasswordResetLinkEmail_FailOnUnconfigured_ThrowsMailDeliveryException() {
        ReflectionTestUtils.setField(emailService, "senderEmail", null);
        emailService.setFailOnUnconfigured(true);

        com.olp.exception.MailDeliveryException ex = assertThrows(
                com.olp.exception.MailDeliveryException.class,
                () -> emailService.sendPasswordResetLinkEmail("user@example.com", "Alice", "http://reset", 15)
        );
        assertFalse(ex.isSmtpConfigured());
    }

    @Test
    void testSendPasswordResetLinkEmail_Configured_DispatchesSuccessfully() throws Exception {
        MimeMessage message = new MimeMessage((Session) null);
        when(mailSender.createMimeMessage()).thenReturn(message);

        emailService.sendPasswordResetLinkEmail("user@example.com", "Alice", "http://reset", 15);

        verify(mailSender).send(message);
        assertEquals("Focotech Password Reset Request", message.getSubject());
    }

    @Test
    void testSendPasswordResetLinkEmail_SmtpRejection_ThrowsMailDeliveryException() {
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage((Session) null));
        doThrow(new MailSendException("SMTP server rejected connection")).when(mailSender).send(any(MimeMessage.class));

        assertThrows(com.olp.exception.MailDeliveryException.class,
                () -> emailService.sendPasswordResetLinkEmail("user@example.com", "Alice", "http://reset", 15));
    }

    @Test
    void testPaymentAndRefundEmails_VerifyMimeContentAttachmentsAndFallbacks() throws Exception {
        // Payment failed email + blank sender short-circuit
        MimeMessage failMsg = new MimeMessage((Session) null);
        when(mailSender.createMimeMessage()).thenReturn(failMsg);
        emailService.sendPaymentFailedEmail("stu@olp.test", "Sam", "Java Course", "ORD-3", "");
        String failBody = htmlOf(failMsg);
        assertTrue(failBody.contains("ORD-3"));
        assertTrue(failBody.contains("Payment authorization was not completed."));

        // Refund confirmation + attachment + blank sender no-op
        MimeMessage refMsg = new MimeMessage((Session) null);
        when(mailSender.createMimeMessage()).thenReturn(refMsg);
        emailService.sendRefundConfirmationEmail("stu@olp.test", "Sam", "Java Course",
                "ORD-4", "RFND-4", new BigDecimal("500.00"), "Duplicate charge");
        String refBody = htmlOf(refMsg);
        assertTrue(refBody.contains("RFND-4"));
        assertTrue(refBody.contains("500.00"));
        assertTrue(refBody.contains("Duplicate charge"));

        // Refund decision (approved vs rejected vs null sender)
        MimeMessage decMsg = new MimeMessage((Session) null);
        when(mailSender.createMimeMessage()).thenReturn(decMsg);
        emailService.sendRefundDecisionEmail("stu@olp.test", "Sam", "Java Course",
                "ORD-5", "APPROVED", "Valid request", new BigDecimal("299.00"));
        assertTrue(decMsg.getSubject().contains("APPROVED"));
        assertTrue(htmlOf(decMsg).contains("Valid request"));

        ReflectionTestUtils.setField(emailService, "senderEmail", "");
        emailService.sendPaymentSuccessEmail("stu@olp.test", "Sam", "C", "O", "T", "I", BigDecimal.TEN, null);
        emailService.sendPaymentFailedEmail("stu@olp.test", "Sam", "C", "O", "reason");
        emailService.sendRefundConfirmationEmail("stu@olp.test", "Sam", "C", "O", "R", BigDecimal.TEN, null);
        emailService.sendRefundDecisionEmail("stu@olp.test", "Sam", "C", "O", "REJECTED", null, null);
        verify(mailSender, times(3)).send(any(MimeMessage.class));
    }

    @Test
    void testNotificationAdminInstructorCourseAndVideoEmails_CoverAllBranchesAndErrorResilience() throws Exception {
        // Blank recipient or blank sender short-circuit
        emailService.sendNotificationEmail("  ", "Sam", "INFO", "Hi", "Msg", null);
        emailService.sendAccountCreatedEmail(null, "Sam", "STUDENT", "tmp");
        emailService.sendCourseInstructorChangeEmail("", "Ada", "Course", "ADDED", "Details");
        emailService.sendInstructorApprovalEmail(null, "Ada", true);
        emailService.sendCourseReviewDecisionEmail(" ", "Ada", "Course", "APPROVED", null);
        verify(mailSender, never()).send(any(MimeMessage.class));

        MimeMessage notifMsg = new MimeMessage((Session) null);
        MimeMessage acctMsg = new MimeMessage((Session) null);
        MimeMessage instChangeMsg = new MimeMessage((Session) null);
        MimeMessage approveMsg = new MimeMessage((Session) null);
        MimeMessage rejectMsg = new MimeMessage((Session) null);
        MimeMessage reviewChangesMsg = new MimeMessage((Session) null);
        MimeMessage reviewRejectedMsg = new MimeMessage((Session) null);
        MimeMessage videoReadyMsg = new MimeMessage((Session) null);
        MimeMessage videoFailMsg = new MimeMessage((Session) null);
        MimeMessage subMsg = new MimeMessage((Session) null);

        when(mailSender.createMimeMessage()).thenReturn(
                notifMsg, acctMsg, instChangeMsg, approveMsg, rejectMsg,
                reviewChangesMsg, reviewRejectedMsg, videoReadyMsg, videoFailMsg, subMsg
        );

        emailService.sendNotificationEmail("u@olp.test", "Sam", "alert", "Deadline", "Due <tomorrow>", "/tasks/1");
        assertTrue(notifMsg.getSubject().contains("[ALERT]"));
        assertTrue(htmlOf(notifMsg).contains("Due &lt;tomorrow&gt;"));
        assertTrue(htmlOf(notifMsg).contains("/tasks/1"));

        emailService.sendAccountCreatedEmail("u@olp.test", "Sam", "INSTRUCTOR", "Tmp@123");
        assertTrue(acctMsg.getSubject().contains("instructor"));
        assertTrue(htmlOf(acctMsg).contains("Tmp@123"));

        emailService.sendCourseInstructorChangeEmail("ada@olp.test", "Ada", "Compilers", "assigned", null);
        assertTrue(instChangeMsg.getSubject().contains("ASSIGNED"));
        assertTrue(htmlOf(instChangeMsg).contains("Your instructor assignment has been updated."));

        emailService.sendInstructorApprovalEmail("ada@olp.test", "Ada", true);
        assertTrue(approveMsg.getSubject().contains("Approved"));
        emailService.sendInstructorApprovalEmail("bob@olp.test", null, false);
        assertTrue(rejectMsg.getSubject().contains("Rejected"));

        emailService.sendCourseReviewDecisionEmail("ada@olp.test", "Ada", "Compilers", "CHANGES_REQUESTED", "Add syllabus");
        assertTrue(reviewChangesMsg.getSubject().contains("Changes Requested"));
        assertTrue(htmlOf(reviewChangesMsg).contains("Add syllabus"));

        emailService.sendCourseReviewDecisionEmail("ada@olp.test", "Ada", "Compilers", "REJECTED", "");
        assertTrue(reviewRejectedMsg.getSubject().contains("Rejected"));

        emailService.sendVideoProcessingStatusEmail("ada@olp.test", "Ada", "lec1.mp4", "Intro", "READY", null);
        assertTrue(videoReadyMsg.getSubject().contains("Video Ready"));

        emailService.sendVideoProcessingStatusEmail("ada@olp.test", null, "lec2.mp4", null, "FAILED", "Corrupt stream");
        assertTrue(videoFailMsg.getSubject().contains("processing failed"));
        assertTrue(htmlOf(videoFailMsg).contains("Corrupt stream"));

        emailService.sendSubscriptionConfirmationEmail("u@olp.test", "Sam", "Systems", "Pro Annual",
                2, new BigDecimal("299.00"), new BigDecimal("598.00"), "2027-01-15T00:00:00", "Visa 4242", "SUB-9");
        String subBody = htmlOf(subMsg);
        assertTrue(subMsg.getSubject().contains("Pro Annual"));
        assertTrue(subBody.contains("2 Months"));
        assertTrue(subBody.contains("2027-01-15"));
        assertTrue(subBody.contains("SUB-9"));

        verify(mailSender, times(10)).send(any(MimeMessage.class));

        // Ensure SMTP exceptions are swallowed gracefully across best-effort notification methods
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage((Session) null));
        doThrow(new MailSendException("SMTP down")).when(mailSender).send(any(MimeMessage.class));
        assertDoesNotThrow(() -> emailService.sendNotificationEmail("u@olp.test", null, null, null, null, null));
        assertDoesNotThrow(() -> emailService.sendAccountCreatedEmail("u@olp.test", null, null, "pwd"));
        assertDoesNotThrow(() -> emailService.sendCourseInstructorChangeEmail("u@olp.test", null, null, null, "x"));
        assertDoesNotThrow(() -> emailService.sendInstructorApprovalEmail("u@olp.test", "Ada", true));
        assertDoesNotThrow(() -> emailService.sendCourseReviewDecisionEmail("u@olp.test", "Ada", "C", "PUBLISHED", "ok"));
        assertDoesNotThrow(() -> emailService.sendVideoProcessingStatusEmail("u@olp.test", "Ada", "v.mp4", "L", "READY", null));
        assertDoesNotThrow(() -> emailService.sendSubscriptionConfirmationEmail("u@olp.test", null, "C", null, 1, null, null, null, null, null));

        // Blank sender checks for video/subscription and association decision
        ReflectionTestUtils.setField(emailService, "senderEmail", "");
        emailService.sendVideoProcessingStatusEmail("u@olp.test", "Ada", "v.mp4", "L", "READY", null);
        emailService.sendSubscriptionConfirmationEmail("u@olp.test", "Sam", "C", "M", 1, BigDecimal.TEN, BigDecimal.TEN, "2026-12-01", "UPI", "SUB-1");
        assertTrue(emailService.isSmtpConfigured() == false);
    }
}
