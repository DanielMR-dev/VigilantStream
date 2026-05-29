package com.vigilantstream.infrastructure.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final String apiUsername;
    private final String apiPassword;
    private final List<String> corsAllowedOrigins;

    public SecurityConfig(
            @Value("${app.security.api-username}") String apiUsername,
            @Value("${app.security.api-password}") String apiPassword,
            @Value("${app.security.cors-allowed-origins}") String corsAllowedOrigins) {
        this.apiUsername = apiUsername;
        this.apiPassword = new BCryptPasswordEncoder(12).encode(apiPassword);
        this.corsAllowedOrigins = Arrays.stream(corsAllowedOrigins.split(","))
                .map(String::trim)
                .toList();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                // CSRF disabled — REST API is stateless
                .csrf(AbstractHttpConfigurer::disable)
                // CORS with configurable origins
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                // Stateless session — no JSESSIONID cookies, no server-side session
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // HTTP Basic authentication
                .httpBasic(Customizer.withDefaults())
                .authorizeHttpRequests(auth -> auth
                        // Health and info endpoints are public (no auth required)
                        .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                        // All API endpoints require authentication
                        .requestMatchers("/api/**").authenticated()
                        // Everything else is denied by default (secure-by-default)
                        .anyRequest().denyAll())
                .build();
    }

    @Bean
    public UserDetailsService userDetailsService() {
        var user = User.builder()
                .username(apiUsername)
                .password(apiPassword)
                .roles("API_CLIENT", "SIEM_ADMIN")
                .build();
        return new InMemoryUserDetailsManager(user);
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(corsAllowedOrigins);
        configuration.setAllowedMethods(List.of("GET", "POST", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Request-ID"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
