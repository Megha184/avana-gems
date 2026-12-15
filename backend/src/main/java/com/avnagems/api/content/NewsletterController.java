package com.avnagems.api.content;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import java.util.Locale;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public newsletter subscription endpoint for the storefront footer/hero form. */
@RestController
@RequestMapping("/api/newsletter")
public class NewsletterController {

    private final JdbcTemplate jdbc;

    public NewsletterController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record SubscribeRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Please enter a valid email address")
            String email) {}

    @PostMapping("/subscribe")
    public Map<String, Object> subscribe(@Valid @RequestBody SubscribeRequest req) {
        String normalized = req.email().trim().toLowerCase(Locale.ROOT);
        jdbc.update(
                "INSERT INTO newsletter_subscribers (email) VALUES (?) ON CONFLICT (email) DO NOTHING",
                normalized);
        return Map.of("subscribed", true, "message", "Thank you for subscribing!");
    }
}
