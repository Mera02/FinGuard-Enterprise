
package com.finguard.enterprise.useradministration;

import com.finguard.enterprise.useradministration
    .UserAdministrationService.UserView;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/users")
@PreAuthorize("hasRole('ADMINISTRATOR')")
public class UserAdministrationController {

    private final UserAdministrationService service;

    public UserAdministrationController(
            UserAdministrationService service) {
        this.service = service;
    }

    public record CreateUserRequest(
        String loginIdentifier,
        String password,
        String roleCode
    ) {}

    @GetMapping
    public List<UserView> list(
            Authentication authentication) {

        return service.listUsers(authentication);
    }

    @PostMapping
    public ResponseEntity<UserView> create(
            @RequestBody CreateUserRequest request,
            Authentication authentication) {

        if (request == null) {
            throw new IllegalArgumentException(
                "User information is required"
            );
        }

        UserView created = service.createUser(
            request.loginIdentifier(),
            request.password(),
            request.roleCode(),
            authentication
        );

        return ResponseEntity
            .status(HttpStatus.CREATED)
            .body(created);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> badRequest(
            IllegalArgumentException ex) {

        return ResponseEntity.badRequest()
            .body(Map.of("message", ex.getMessage()));
    }
}
