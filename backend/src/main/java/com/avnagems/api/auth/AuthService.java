package com.avnagems.api.auth;

import com.avnagems.api.auth.dto.AuthResponse;
import com.avnagems.api.auth.dto.RegisterRequest;
import com.avnagems.api.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final String CODE_EMAIL_TAKEN = "EMAIL_TAKEN";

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
        if (users.existsByEmail(req.email())) {
            throw new ApiException(HttpStatus.CONFLICT, CODE_EMAIL_TAKEN,
                    "An account with this email already exists");
        }
        User user = new User();
        user.setName(req.name());
        user.setEmail(req.email());
        user.setPhone(req.phone());
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setRole(Role.CUSTOMER);
        users.save(user);
        return toAuthResponse(user);
    }

    AuthResponse toAuthResponse(User user) {
        return new AuthResponse(
                jwt.issueAccessToken(user.getId(), user.getEmail(), user.getRole()),
                jwt.issueRefreshToken(user.getId()),
                new AuthResponse.UserSummary(
                        user.getId(), user.getName(), user.getEmail(), user.getRole()));
    }
}
