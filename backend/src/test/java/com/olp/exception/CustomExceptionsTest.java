package com.olp.exception;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CustomExceptionsTest {

    @Test
    void allCustomExceptions_preserveMessageReasonAndStatusFlags() {
        assertEquals("account locked", new AccountStatusException("account locked").getMessage());
        assertEquals("late submission", new AssignmentLateException("late submission").getMessage());
        assertInstanceOf(IllegalStateException.class, new AssignmentLateException("late submission"));
        assertEquals("dup email", new DuplicateEmailException("dup email").getMessage());

        ExamIneligibleException examEx = new ExamIneligibleException("NOT_ENROLLED", "Must enroll first");
        assertEquals("NOT_ENROLLED", examEx.getReason());
        assertEquals("NOT_ENROLLED: Must enroll first", examEx.getMessage());
        assertInstanceOf(IllegalStateException.class, examEx);

        assertEquals("bad creds", new InvalidCredentialsException("bad creds").getMessage());

        MailDeliveryException mailUnconf = new MailDeliveryException("no smtp", false);
        assertEquals("no smtp", mailUnconf.getMessage());
        assertFalse(mailUnconf.isSmtpConfigured());
        MailDeliveryException mailConf = new MailDeliveryException("smtp err", new RuntimeException("io"));
        assertTrue(mailConf.isSmtpConfigured());
        assertNotNull(mailConf.getCause());
        assertTrue(new MailDeliveryException("smtp simple").isSmtpConfigured());

        assertEquals("otp expired", new OtpExpiredException("otp expired").getMessage());
        assertEquals("otp invalid", new OtpInvalidException("otp invalid").getMessage());

        PaymentOrderExpiredException orderEx = new PaymentOrderExpiredException("expired order");
        assertEquals("expired order", orderEx.getMessage());
        assertInstanceOf(IllegalStateException.class, orderEx);

        QuizAttemptExpiredException quizEx = new QuizAttemptExpiredException("time up");
        assertEquals("time up", quizEx.getMessage());
        assertInstanceOf(IllegalStateException.class, quizEx);

        assertEquals("missing", new ResourceNotFoundException("missing").getMessage());
        assertEquals("too many", new TooManyOtpAttemptsException("too many").getMessage());
    }
}
