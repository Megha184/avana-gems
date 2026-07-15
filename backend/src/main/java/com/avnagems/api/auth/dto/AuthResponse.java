package com.avnagems.api.auth.dto;

import com.avnagems.api.auth.Role;

public record AuthResponse(String accessToken, String refreshToken, UserSummary user) {
    public record UserSummary(Long id, String name, String email, Role role) {}
}
