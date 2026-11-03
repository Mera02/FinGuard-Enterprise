
package com.finguard.enterprise.useradministration;

import java.util.Set;

public final class UserAccountRules {

    private static final Set<String> APPROVED_ROLES =
        Set.of(
            "ADMINISTRATOR",
            "FRAUD_ANALYST",
            "SUPERVISOR"
        );

    private UserAccountRules() {
    }

    public static String requireLoginIdentifier(
            String loginIdentifier) {

        if (loginIdentifier == null ||
                loginIdentifier.isBlank()) {
            throw new IllegalArgumentException(
                "Login identifier is required"
            );
        }

        return loginIdentifier;
    }

    public static String requireRole(String roleCode) {

        if (roleCode == null ||
                !APPROVED_ROLES.contains(roleCode)) {
            throw new IllegalArgumentException(
                "Unsupported user role"
            );
        }

        return roleCode;
    }

    public static String requirePasswordVerifier(
            String passwordVerifier) {

        if (passwordVerifier == null ||
                passwordVerifier.isBlank()) {
            throw new IllegalArgumentException(
                "Password verifier is required"
            );
        }

        return passwordVerifier;
    }
}
