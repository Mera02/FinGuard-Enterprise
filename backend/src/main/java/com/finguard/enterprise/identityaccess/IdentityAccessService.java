
package com.finguard.enterprise.identityaccess;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class IdentityAccessService {

    private final UserAccountRepository repository;
    private final PasswordEncoder passwordEncoder;

    public IdentityAccessService(
            UserAccountRepository repository,
            PasswordEncoder passwordEncoder) {

        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
    }

    // Password verification only.
    // Does not authenticate a user or create a session.
    public boolean verifyStoredPassword(
            String loginIdentifier,
            String rawPassword) {

        if (loginIdentifier == null
                || loginIdentifier.isBlank()
                || rawPassword == null
                || rawPassword.isBlank()) {
            return false;
        }

        return repository.findByLoginIdentifier(loginIdentifier)
            .map(account -> {
                
            if (!"ACTIVE".equals(account.eligibilityCode())) {
                return false;
            }

                try {
                    return passwordEncoder.matches(
                        rawPassword,
                        account.passwordVerifier()
                    );
                } catch (IllegalArgumentException ex) {
                    return false;
                }
            })
            .orElse(false);
    }
}
