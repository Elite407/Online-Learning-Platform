package com.olp.service;

import com.olp.dto.GoogleAuthRequest;
import com.olp.exception.InvalidCredentialsException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Component;
import java.util.Locale;
import java.util.Set;

@Component
class GoogleLoginIdentity {
    private final JwtDecoder decoder;
    private final String audience;

    @org.springframework.beans.factory.annotation.Autowired
    GoogleLoginIdentity(@Value("${app.google.client-id:${GOOGLE_CLIENT_ID:}}") String audience) {
        this(audience, NimbusJwtDecoder.withJwkSetUri("https://www.googleapis.com/oauth2/v3/certs").build());
    }

    GoogleLoginIdentity(String audience, JwtDecoder decoder) {
        this.audience = audience;
        this.decoder = decoder;
    }

    record Identity(String email, String name) {}

    Identity verify(GoogleAuthRequest request) {
        if (audience == null || audience.isBlank()) {
            throw new InvalidCredentialsException(
                    "Google sign-in is not configured on the server. Set GOOGLE_CLIENT_ID to the Web client ID used by the frontend.");
        }
        String credential = request.getIdToken();
        if (credential == null || credential.isBlank() || credential.length() > 8192) throw invalid();
        try {
            Jwt jwt = decoder.decode(credential);
            String issuer = jwt.getClaimAsString("iss");
            String email = jwt.getClaimAsString("email");
            String presenter = jwt.getClaimAsString("azp");
            if (issuer == null || !Set.of("https://accounts.google.com", "accounts.google.com").contains(issuer)
                    || jwt.getAudience() == null || !jwt.getAudience().contains(audience)
                    || (presenter != null && !audience.equals(presenter))
                    || jwt.getExpiresAt() == null || jwt.getSubject() == null || email == null
                    || !Boolean.TRUE.equals(jwt.getClaimAsBoolean("email_verified"))) throw invalid();
            email = email.trim().toLowerCase(Locale.ROOT);
            // Automatic email-based account linking requires Google to control the mailbox.
            String domain = jwt.getClaimAsString("hd");
            if (!email.endsWith("@gmail.com") && (domain == null || !email.endsWith("@" + domain.toLowerCase(Locale.ROOT)))) throw invalid();
            String name = jwt.getClaimAsString("name");
            return new Identity(email, name == null || name.isBlank() ? email : name);
        } catch (JwtException ex) {
            throw invalid();
        }
    }

    private InvalidCredentialsException invalid() {
        return new InvalidCredentialsException("Google sign-in could not be verified. Use a Google-managed account or sign in with your password.");
    }
}
