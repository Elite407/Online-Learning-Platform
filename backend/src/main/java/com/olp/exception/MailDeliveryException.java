package com.olp.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Thrown when an email cannot be sent due to unconfigured SMTP or delivery failure.
 */
@ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
public class MailDeliveryException extends RuntimeException {

    private final boolean smtpConfigured;

    public MailDeliveryException(String message) {
        super(message);
        this.smtpConfigured = true;
    }

    public MailDeliveryException(String message, boolean smtpConfigured) {
        super(message);
        this.smtpConfigured = smtpConfigured;
    }

    public MailDeliveryException(String message, Throwable cause) {
        super(message, cause);
        this.smtpConfigured = true;
    }

    public boolean isSmtpConfigured() {
        return smtpConfigured;
    }
}
