package com.avnagems.api.content;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Public Contact Us inquiry endpoint storing customer messages for the sanctuary team. */
@RestController
@RequestMapping("/api/contact")
public class ContactController {

    private final JdbcTemplate jdbc;

    public ContactController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record ContactRequest(
            @NotBlank(message = "Name is required")
            @Size(max = 120)
            String name,
            @NotBlank(message = "Email is required")
            @Email(message = "Please enter a valid email address")
            @Size(max = 255)
            String email,
            @Size(max = 40)
            String orderRef,
            @NotBlank(message = "Message is required")
            @Size(max = 2000)
            String message) {}

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> submit(@Valid @RequestBody ContactRequest req) {
        String normalizedEmail = req.email().trim().toLowerCase(Locale.ROOT);
        String orderRef = req.orderRef() == null || req.orderRef().isBlank() ? null : req.orderRef().trim();
        jdbc.update(
                "INSERT INTO contact_messages (name, email, order_ref, message) VALUES (?, ?, ?, ?)",
                req.name().trim(),
                normalizedEmail,
                orderRef,
                req.message().trim());
        return Map.of(
                "received", true,
                "message", "Thank you for reaching out — our team will reply within 24 business hours.");
    }
}
