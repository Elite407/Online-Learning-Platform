package com.olp.dto;

import jakarta.validation.constraints.NotBlank;

public class SendMobileOtpRequest {

    @NotBlank(message = "Phone number is required")
    private String phoneNumber;

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public void setPhoneNumber(String phoneNumber) {
        this.phoneNumber = phoneNumber;
    }
}
