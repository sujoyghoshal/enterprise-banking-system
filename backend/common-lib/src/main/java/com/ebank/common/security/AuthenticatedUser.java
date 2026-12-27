package com.ebank.common.security;

import java.util.Set;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** The caller, taken from the validated JWT: subject = user id, plus email and roles. */
public record AuthenticatedUser(UUID id, String email, Set<String> roles) {

    public static AuthenticatedUser from(Authentication authentication) {
        if (!(authentication instanceof JwtAuthenticationToken jwtAuth)) {
            throw new IllegalStateException("Expected a JWT-authenticated request");
        }
        Set<String> roles = new java.util.HashSet<>();
        for (GrantedAuthority a : jwtAuth.getAuthorities()) {
            if (a.getAuthority().startsWith("ROLE_")) {
                roles.add(a.getAuthority().substring(5));
            }
        }
        return new AuthenticatedUser(UUID.fromString(jwtAuth.getToken().getSubject()),
                jwtAuth.getToken().getClaimAsString("email"), Set.copyOf(roles));
    }

    public boolean isAdmin() {
        return roles.contains("ADMIN");
    }
}
