
package com.finguard.enterprise.identityaccess;

import java.util.Optional;
import java.util.UUID;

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

    public Optional<VerifiedAccount> verifyCredentials(
            String loginIdentifier,
            String rawPassword) {

        if (loginIdentifier == null
                || loginIdentifier.isBlank()
                || rawPassword == null
                || rawPassword.isBlank()) {
            return Optional.empty();
        }

        return repository.findByLoginIdentifier(loginIdentifier)
            .filter(account ->
                "ACTIVE".equals(account.eligibilityCode()))
            .filter(account -> {
                try {
                    return passwordEncoder.matches(
                        rawPassword,
                        account.passwordVerifier()
                    );
                } catch (IllegalArgumentException ex) {
                    return false;
                }
            })
            .map(account -> new VerifiedAccount(
                account.id(),
                account.roleCode()
            ));
    }

    public boolean verifyStoredPassword(
            String loginIdentifier,
            String rawPassword) {

        return verifyCredentials(
            loginIdentifier, rawPassword
        ).isPresent();
    }

    public record VerifiedAccount(
        UUID id,
        String roleCode
    ) {}
}
