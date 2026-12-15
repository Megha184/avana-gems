package com.avnagems.api.auth;

import com.avnagems.api.auth.dto.AuthResponse;
import com.avnagems.api.auth.dto.LoginRequest;
import com.avnagems.api.auth.dto.RegisterRequest;
import com.avnagems.api.auth.dto.ResetPasswordRequest;
import com.avnagems.api.common.ApiException;
import io.jsonwebtoken.JwtException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final String CODE_EMAIL_TAKEN = "EMAIL_TAKEN";
    private static final String CODE_BAD_CREDENTIALS = "BAD_CREDENTIALS";
    private static final String CODE_INVALID_TOKEN = "INVALID_TOKEN";
    private static final String TYPE_REFRESH = "refresh";
    private static final String MSG_INVALID_TOKEN = "Invalid or expired refresh token";

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwt;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, JwtService jwt) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwt = jwt;
    }

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String email = normalizeEmail(req.email());
        if (users.existsByEmail(email)) {
            throw new ApiException(HttpStatus.CONFLICT, CODE_EMAIL_TAKEN,
                    "An account with this email already exists");
        }
        User user = new User();
        user.setName(req.name());
        user.setEmail(email);
        user.setPhone(req.phone());
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setRole(Role.CUSTOMER);
        users.save(user);
        return toAuthResponse(user);
    }

    public AuthResponse login(LoginRequest req) {
        User user = users.findByEmail(normalizeEmail(req.email()))
                .filter(u -> passwordEncoder.matches(req.password(), u.getPasswordHash()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED,
                        CODE_BAD_CREDENTIALS, "Invalid email or password"));
        return toAuthResponse(user);
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest req) {
        User user = users.findByEmail(normalizeEmail(req.email()))
                .filter(u -> u.getRole() == Role.CUSTOMER && req.phone().trim().equals(u.getPhone()))
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST,
                        "PASSWORD_RESET_INVALID", "Email and registered phone number do not match"));
        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        users.save(user);
    }

    public AuthResponse refresh(String refreshToken) {
        JwtService.TokenClaims claims;
        try {
            claims = jwt.parse(refreshToken);
        } catch (JwtException | IllegalArgumentException e) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, CODE_INVALID_TOKEN, MSG_INVALID_TOKEN);
        }
        if (!TYPE_REFRESH.equals(claims.type())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, CODE_INVALID_TOKEN, MSG_INVALID_TOKEN);
        }
        User user = users.findById(claims.userId())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED,
                        CODE_INVALID_TOKEN, MSG_INVALID_TOKEN));
        return toAuthResponse(user);
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(java.util.Locale.ROOT);
    }

    public AuthResponse.UserSummary currentUser(Long userId) {
        User user = users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED,
                        CODE_INVALID_TOKEN, "User no longer exists"));
        return new AuthResponse.UserSummary(
                user.getId(), user.getName(), user.getEmail(), user.getRole());
    }

    AuthResponse toAuthResponse(User user) {
        return new AuthResponse(
                jwt.issueAccessToken(user.getId(), user.getEmail(), user.getRole()),
                jwt.issueRefreshToken(user.getId()),
                new AuthResponse.UserSummary(
                        user.getId(), user.getName(), user.getEmail(), user.getRole()));
    }
}
