package com.avnagems.api.config;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private static final String PATH_REGISTER = "/api/auth/register";
    private static final String PATH_LOGIN = "/api/auth/login";
    private static final String PATH_REFRESH = "/api/auth/refresh";
    private static final String PATH_RESET_PASSWORD = "/api/auth/reset-password";
    private static final String PATH_HEALTH = "/api/health";
    private static final String PATH_PRODUCTS = "/api/products/**";
    private static final String PATH_COLLECTIONS = "/api/collections/**";
    private static final String PATH_CONTENT = "/api/content/**";
    private static final String PATH_BLOG = "/api/blog/**";
    private static final String PATH_QUIZ = "/api/quiz";
    private static final String PATH_QUIZ_SUBMIT = "/api/quiz/submit";
    private static final String PATH_ANALYTICS_VISIT = "/api/analytics/visit";
    private static final String PATH_NEWSLETTER_SUBSCRIBE = "/api/newsletter/subscribe";
    private static final String PATH_CONTACT = "/api/contact";
    private static final String PATH_SITEMAP = "/sitemap.xml";
    private static final String PATH_GUEST = "/api/guest/**";
    private static final String PATH_PAYMENT_WEBHOOK = "/api/payments/webhook";
    private static final String PATH_ADMIN = "/api/admin/**";
    private static final String PATH_MEDIA = "/media/**";

    private static final String BODY_UNAUTHENTICATED =
            "{\"code\":\"UNAUTHENTICATED\",\"message\":\"Authentication required\"}";
    private static final String BODY_FORBIDDEN =
            "{\"code\":\"FORBIDDEN\",\"message\":\"Insufficient permissions\"}";

    private final JwtAuthFilter jwtAuthFilter;

    public SecurityConfig(JwtAuthFilter jwtAuthFilter) {
        this.jwtAuthFilter = jwtAuthFilter;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(reqs -> reqs
                        .requestMatchers(PATH_REGISTER, PATH_LOGIN, PATH_REFRESH, PATH_RESET_PASSWORD, PATH_HEALTH).permitAll()
                        // Public catalog reads; GET /api/products/** also covers
                        // the public product reviews endpoint GET /api/products/{slug}/reviews.
                        .requestMatchers(HttpMethod.GET, PATH_PRODUCTS, PATH_COLLECTIONS).permitAll()
                        // Published content blocks are publicly readable (Req 10.4).
                        .requestMatchers(HttpMethod.GET, PATH_CONTENT).permitAll()
                        // Public journal/blog reads.
                        .requestMatchers(HttpMethod.GET, PATH_BLOG).permitAll()
                        // Public quiz: read the active quiz and submit answers (no auth).
                        .requestMatchers(HttpMethod.GET, PATH_QUIZ, PATH_SITEMAP).permitAll()
                        .requestMatchers(HttpMethod.POST, PATH_QUIZ_SUBMIT, PATH_ANALYTICS_VISIT, PATH_NEWSLETTER_SUBSCRIBE, PATH_CONTACT).permitAll()
                        // Public guest checkout endpoints; per-order reads/actions require a
                        // constant-time-verified 256-bit guest token.
                        .requestMatchers(PATH_GUEST).permitAll()
                        // Admin-uploaded media is publicly readable (product images/videos).
                        .requestMatchers(HttpMethod.GET, PATH_MEDIA).permitAll()
                        // Razorpay webhook is unauthenticated; its security is the
                        // HMAC-SHA256 signature verified by the Webhook_Handler (Req 10.4).
                        .requestMatchers(HttpMethod.POST, PATH_PAYMENT_WEBHOOK).permitAll()
                        .requestMatchers(PATH_ADMIN).hasRole("ADMIN")
                        .anyRequest().authenticated())
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((req, res, e) -> {
                            res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                            res.setContentType("application/json");
                            res.getWriter().write(BODY_UNAUTHENTICATED);
                        })
                        .accessDeniedHandler((req, res, e) -> {
                            res.setStatus(HttpServletResponse.SC_FORBIDDEN);
                            res.setContentType("application/json");
                            res.getWriter().write(BODY_FORBIDDEN);
                        }))
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}
