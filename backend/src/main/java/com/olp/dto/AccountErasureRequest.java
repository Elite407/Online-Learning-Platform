package com.olp.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Re-authentication payload required before executing Right-to-Erasure (Issue #315, NFR-31).
 */
public class AccountErasureRequest {

    @NotBlank(message = "Current password is required to confirm account erasure")
    private String password;

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
}
