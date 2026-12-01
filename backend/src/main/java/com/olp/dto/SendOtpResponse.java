package com.olp.dto;

public class SendOtpResponse {

    private final String message;
    private final String maskedEmail;
    private final String maskedPhone;

    public SendOtpResponse(String message, String maskedEmail) {
        this(message, maskedEmail, null);
    }

    public SendOtpResponse(String message, String maskedEmail, String maskedPhone) {
        this.message = message;
        this.maskedEmail = maskedEmail;
        this.maskedPhone = maskedPhone;
    }

    public String getMessage() {
        return message;
    }

    public String getMaskedEmail() {
        return maskedEmail;
    }

    public String getMaskedPhone() {
        return maskedPhone;
    }
}
