package com.avnagems.api.auth;

import com.avnagems.api.auth.dto.AuthResponse;
import com.avnagems.api.auth.dto.LoginRequest;
import com.avnagems.api.auth.dto.RefreshRequest;
import com.avnagems.api.auth.dto.RegisterRequest;
import com.avnagems.api.auth.dto.ResetPasswordRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest req) {
        return auth.register(req);
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest req) {
        return auth.login(req);
    }

    @PostMapping("/refresh")
    public AuthResponse refresh(@Valid @RequestBody RefreshRequest req) {
        return auth.refresh(req.refreshToken());
    }

    @PostMapping("/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@Valid @RequestBody ResetPasswordRequest req) {
        auth.resetPassword(req);
    }

    @GetMapping("/me")
    public AuthResponse.UserSummary me(java.security.Principal principal) {
        return auth.currentUser(Long.valueOf(principal.getName()));
    }
}
