
package com.finguard.enterprise.identityaccess;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class IdentityAccessServiceTest {

    private UserAccountRepository repository;
    private PasswordEncoder passwordEncoder;
    private IdentityAccessService service;

    @BeforeEach
    void setUp() {
        repository = mock(UserAccountRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);

        service = new IdentityAccessService(
            repository, passwordEncoder
        );
    }

    private UserAccountRepository.StoredAccount testAccount() {
        return new UserAccountRepository.StoredAccount(
            UUID.randomUUID(),
            "stored-password-hash",
            "FRAUD_ANALYST",
            "ACTIVE"
        );
    }

    @Test
    void correctPasswordMatches() {
        when(repository.findByLoginIdentifier("analyst"))
            .thenReturn(Optional.of(testAccount()));

        when(passwordEncoder.matches(
            "CorrectPassword",
            "stored-password-hash"
        )).thenReturn(true);

        assertTrue(service.verifyStoredPassword(
            "analyst", "CorrectPassword"
        ));
    }

    @Test
    void incorrectPasswordFails() {
        when(repository.findByLoginIdentifier("analyst"))
            .thenReturn(Optional.of(testAccount()));

        assertFalse(service.verifyStoredPassword(
            "analyst", "WrongPassword"
        ));
    }

    
    @Test
    void inactiveAccountFails() {
        var account = new UserAccountRepository.StoredAccount(
            UUID.randomUUID(),
            "stored-password-hash",
            "FRAUD_ANALYST",
            "INACTIVE"
        );

        when(repository.findByLoginIdentifier("inactive"))
            .thenReturn(Optional.of(account));

        assertFalse(service.verifyStoredPassword(
            "inactive", "CorrectPassword"
        ));
    }


    @Test
    void unknownUserFails() {
        when(repository.findByLoginIdentifier("unknown"))
            .thenReturn(Optional.empty());

        assertFalse(service.verifyStoredPassword(
            "unknown", "Password123"
        ));
    }

    @Test
    void missingCredentialsFail() {
        assertFalse(service.verifyStoredPassword(
            "", "Password123"
        ));

        assertFalse(service.verifyStoredPassword(
            "analyst", ""
        ));

        assertFalse(service.verifyStoredPassword(
            null, null
        ));
    }
}
