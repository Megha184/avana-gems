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
    private static final String PATH_HEALTH = "/api/health";
    private static final String PATH_PRODUCTS = "/api/products/**";
    private static final String PATH_COLLECTIONS = "/api/collections/**";
    private static final String PATH_ADMIN = "/api/admin/**";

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
                        .requestMatchers(PATH_REGISTER, PATH_LOGIN, PATH_REFRESH, PATH_HEALTH).permitAll()
                        .requestMatchers(HttpMethod.GET, PATH_PRODUCTS, PATH_COLLECTIONS).permitAll()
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
