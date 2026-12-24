package com.saba.api.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

@Component
public class RestaurantRoleAuthorizer {

    public String require(UUID restaurantId, StaffRole requiredRole) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication) || !authentication.isAuthenticated()) {
            throw new AccessDeniedException("A restaurant-scoped staff identity is required.");
        }

        Object claim = jwtAuthentication.getToken().getClaims().get("restaurant_roles");
        if (!(claim instanceof Map<?, ?> restaurantRoles)) {
            throw new AccessDeniedException("The staff identity has no restaurant role assignments.");
        }
        Object roles = restaurantRoles.get(restaurantId.toString());
        if (!(roles instanceof Collection<?> roleNames)) {
            throw new AccessDeniedException("The staff identity is not assigned to this restaurant.");
        }
        boolean authorized = roleNames.stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .map(name -> name.startsWith("ROLE_") ? name.substring(5) : name)
                .map(name -> {
                    try {
                        return StaffRole.valueOf(name);
                    } catch (IllegalArgumentException exception) {
                        return null;
                    }
                })
                .filter(java.util.Objects::nonNull)
                .anyMatch(role -> role.includes(requiredRole));
        if (!authorized) {
            throw new AccessDeniedException("The staff identity lacks the required restaurant role.");
        }
        return jwtAuthentication.getToken().getSubject();
    }
}

