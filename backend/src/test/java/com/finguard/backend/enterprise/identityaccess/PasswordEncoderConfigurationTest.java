
package com.finguard.enterprise.identityaccess;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;

class PasswordEncoderConfigurationTest {

    private final PasswordEncoder encoder =
        new PasswordEncoderConfiguration().passwordEncoder();

    @Test
    void correctPasswordMatchesRealHash() {
        String password = "TestPassword123!";
        String hash = encoder.encode(password);

        assertNotEquals(password, hash);
        assertTrue(encoder.matches(password, hash));
    }

    @Test
    void incorrectPasswordIsRejected() {
        String hash = encoder.encode("CorrectPassword123!");

        assertFalse(encoder.matches("WrongPassword", hash));
    }
}
