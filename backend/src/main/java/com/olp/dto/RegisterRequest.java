package com.olp.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class RegisterRequest {

    @NotBlank(message = "Name is required")
    @Size(max = 100, message = "Name must be 100 characters or fewer")
    private String name;

    @NotBlank(message = "Email is required")
    @Email(message = "Email must be a valid email address")
    private String email;

    @Pattern(regexp = "^(\\+?[1-9]\\d{7,14})?$", message = "Phone number must be 8 to 15 digits (optional + country code)")
    private String phoneNumber;

    @NotBlank(message = "Password is required")
    @Size(min = 8, max = 100, message = "Password must be between 8 and 100 characters")
    private String password;

    @NotBlank(message = "Role is required")
    @Pattern(regexp = "^(student|instructor)$", message = "Role must be 'student' or 'instructor'")
    private String role;

    // Fields for instructor registration (FR-I01)
    private String expertise;
    private String qualification;

    // ===== Constructors =====

    public RegisterRequest() {}

    public RegisterRequest(String name, String email, String password, String role) {
        this.name = name;
        this.email = email;
        this.password = password;
        this.role = role;
    }

    public RegisterRequest(String name, String email, String password, String role, String expertise, String qualification) {
        this.name = name;
        this.email = email;
        this.password = password;
        this.role = role;
        this.expertise = expertise;
        this.qualification = qualification;
    }

    // ===== Getters and Setters =====

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPhoneNumber() { return phoneNumber; }
    public void setPhoneNumber(String phoneNumber) { this.phoneNumber = phoneNumber; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }

    public String getExpertise() { return expertise; }
    public void setExpertise(String expertise) { this.expertise = expertise; }

    public String getQualification() { return qualification; }
    public void setQualification(String qualification) { this.qualification = qualification; }

    public String getExpertiseAreas() { return expertise; }
    public void setExpertiseAreas(String expertiseAreas) { this.expertise = expertiseAreas; }

    public String getQualifications() { return qualification; }
    public void setQualifications(String qualifications) { this.qualification = qualifications; }
}
