package com.klu.security;

import java.security.Principal;

/**
 * Authenticated user principal extracted strictly from validated JWT claims.
 * Implements java.security.Principal so authentication.getName() returns the username
 * while retaining verified userId and role for ownership checks.
 */
public class UserPrincipal implements Principal {

    private final Long userId;
    private final String username;
    private final String role;

    public UserPrincipal(Long userId, String username, String role) {
        this.userId = userId;
        this.username = username;
        this.role = role;
    }

    public Long getUserId() {
        return userId;
    }

    public String getUsername() {
        return username;
    }

    public String getRole() {
        return role;
    }

    public boolean isLibrarian() {
        return "LIBRARIAN".equalsIgnoreCase(role);
    }

    public boolean isFaculty() {
        return "FACULTY".equalsIgnoreCase(role);
    }

    @Override
    public String getName() {
        return username;
    }
}
