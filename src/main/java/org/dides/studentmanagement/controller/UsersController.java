package org.dides.studentmanagement.controller;

import org.dides.studentmanagement.dto.AuthRequest;
import org.dides.studentmanagement.dto.AuthResponse;
import org.dides.studentmanagement.dto.UserDTO;
import org.dides.studentmanagement.enums.Roles;
import org.dides.studentmanagement.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
public class UsersController {

    @Autowired
    private UserService userService;

    @Autowired private org.dides.studentmanagement.repo.UserRepo users;
    @Autowired private org.dides.studentmanagement.repo.StudentProfileRepo profiles;

    @DeleteMapping("/admin/users/{id}")
    @PreAuthorize("hasAuthority('USER_DELETE')")
    public ResponseEntity<?> deleteUser(@PathVariable Long id, java.security.Principal principal) {
        var account = users.findById(id).orElse(null);
        if (account == null) return ResponseEntity.notFound().build();
        if (account.getEmail().equalsIgnoreCase(principal.getName()) || profiles.findByUserId(id).isPresent()) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", "Your own account and accounts linked to student records must be retained"));
        }
        try {
            users.delete(account);
            return ResponseEntity.noContent().build();
        } catch (org.springframework.dao.DataIntegrityViolationException ex) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", "This account is linked to college records and cannot be deleted"));
        }
    }

    // =========================================================================
    // PUBLIC ENDPOINTS (No Auth Required)
    // =========================================================================

    @PostMapping("/auth/register")
    public ResponseEntity<?> register(@RequestBody UserDTO userDTO) {
        try {
            userDTO.setRole(Roles.STUDENT);
            return ResponseEntity.status(HttpStatus.CREATED).body(userService.register(userDTO));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Collections.singletonMap("error", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Collections.singletonMap("error", e.getMessage()));
        }
    }

    @PostMapping("/auth/login")
    public ResponseEntity<?> login(@RequestBody AuthRequest authRequest, jakarta.servlet.http.HttpServletRequest request) {
        try {
            AuthResponse res = userService.verify(authRequest);
            request.setAttribute("audit.actor", authRequest.getEmail());
            request.setAttribute("audit.role", String.join(", ", res.getRoles()));
            return ResponseEntity.ok(res);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Collections.singletonMap("error", "Invalid username or password"));
        }
    }

    // =========================================================================
    // ADMIN / STAFF ENDPOINTS (Requires Permissions)
    // =========================================================================

    /** READ: List all users. */
    @GetMapping("/list-All")
    @PreAuthorize("hasAuthority('USER_READ')")
    public ResponseEntity<List<UserDTO>> getAllUsers() {
        return ResponseEntity.ok(userService.list());
    }

    /** READ: Get a specific user. (Allows users to view their own profile too). */
    @GetMapping("/get-user/{id}")
    @PreAuthorize("hasAuthority('USER_READ') or #id == authentication.principal.id")
    public ResponseEntity<?> getUserById(@PathVariable Long id) {
        Optional<UserDTO> userDTO = userService.findById(id);
        return userDTO.<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Collections.singletonMap("error", "User not found")));
    }

    /** CREATE: Admin-only user creation (can assign any role). */
    @PostMapping("/admin/users")
    @PreAuthorize("hasAuthority('USER_CREATE') or hasRole('ADMIN')")
    public ResponseEntity<?> createUser(@RequestBody UserDTO userDTO) {
        try {
            // Unlike /auth/register, this respects the role sent in the payload.
            return ResponseEntity.status(HttpStatus.CREATED).body(userService.register(userDTO));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Collections.singletonMap("error", e.getMessage()));
        }
    }

    /** UPDATE: Edit user details (name, email, password). */
    @PutMapping("/update-user/{id}")
    @PreAuthorize("hasAuthority('USER_UPDATE')")
    public ResponseEntity<?> updateUser(@PathVariable Long id, @RequestBody UserDTO userDTO) {
        try {
            return ResponseEntity.ok(userService.updateUser(id, userDTO));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Collections.singletonMap("error", "User not found for update"));
        }
    }

    @GetMapping("/admin/permissions")
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('ROLE_MANAGE')")
    public java.util.Set<org.dides.studentmanagement.enums.Permission> permissionCatalog() {
        return org.dides.studentmanagement.enums.Permission.delegable();
    }

    public record PermissionSelection(java.util.Set<org.dides.studentmanagement.enums.Permission> permissions) {}

    @PutMapping("/admin/users/{id}/permissions")
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('ROLE_MANAGE')")
    public UserDTO updatePermissions(@PathVariable Long id, @RequestBody PermissionSelection selection,
                                     jakarta.servlet.http.HttpServletRequest request) {
        UserDTO updated = userService.updatePermissions(id, selection.permissions());
        request.setAttribute("audit.detail", "Effective permissions: " + updated.getPermissions().stream().sorted()
                .collect(java.util.stream.Collectors.joining(", ")));
        return updated;
    }

    /** UPDATE: Change a user's role. */
    @PutMapping("/admin/users/{id}/role")
    @PreAuthorize("hasAuthority('ROLE_MANAGE')")
    public ResponseEntity<?> updateRole(@PathVariable Long id, @RequestBody Map<String, String> body,
                                        jakarta.servlet.http.HttpServletRequest request) {
        try {
            Roles role = Roles.valueOf(body.get("role"));
            UserDTO updated = userService.updateRole(id, role);
            request.setAttribute("audit.detail", "Role set to " + role.name());
            return ResponseEntity.ok(updated);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(Collections.singletonMap("error", "Invalid role"));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Collections.singletonMap("error", "User not found"));
        }
    }


}
