package com.olp.service;

import com.olp.dto.GoogleAuthRequest;
import com.olp.exception.InvalidCredentialsException;
import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import java.security.*;
import java.security.interfaces.RSAPublicKey;
import java.util.Date;
import static org.junit.jupiter.api.Assertions.*;

class GoogleLoginIdentityTest {
    @Test void rejectsGoogleLoginWhenServerAudienceIsNotConfigured() {
        GoogleLoginIdentity verifier = new GoogleLoginIdentity("", token -> {
            throw new AssertionError("The token decoder must not be called without a configured audience");
        });
        GoogleAuthRequest request = new GoogleAuthRequest(null, null, "credential");

        InvalidCredentialsException error = assertThrows(
                InvalidCredentialsException.class, () -> verifier.verify(request));

        assertTrue(error.getMessage().contains("GOOGLE_CLIENT_ID"));
    }

    @Test void verifiesSignatureAudienceAndMailboxBeforeReturningIdentity() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair keys = generator.generateKeyPair();
        GoogleLoginIdentity verifier = new GoogleLoginIdentity("course-app",
                NimbusJwtDecoder.withPublicKey((RSAPublicKey) keys.getPublic()).build());
        GoogleAuthRequest request = new GoogleAuthRequest(null,null,null);
        request.setIdToken(credential(keys, "course-app", true));
        assertEquals("student@gmail.com", verifier.verify(request).email());
        request.setIdToken(credential(keys, "another-app", true));
        assertThrows(InvalidCredentialsException.class, () -> verifier.verify(request));
        request.setIdToken(credential(keys, "course-app", false));
        assertThrows(InvalidCredentialsException.class, () -> verifier.verify(request));
        request.setIdToken(credential(generator.generateKeyPair(), "course-app", true));
        assertThrows(InvalidCredentialsException.class, () -> verifier.verify(request));
    }

    private String credential(KeyPair keys, String audience, boolean verified) throws JOSEException {
        JWTClaimsSet claims = new JWTClaimsSet.Builder().subject("fixture").issuer("https://accounts.google.com")
                .audience(audience).expirationTime(new Date(System.currentTimeMillis()+60000))
                .claim("email", "student@gmail.com").claim("email_verified", verified).build();
        SignedJWT signed = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
        signed.sign(new RSASSASigner(keys.getPrivate()));
        return signed.serialize();
    }
}
