package com.klu.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.time.LocalDateTime;

@Configuration
public class SecurityConfig {

    @Autowired
    private JwtFilter jwtFilter;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                // Overdue management strictly for librarians
                .requestMatchers(HttpMethod.GET, "/loans/overdue").hasRole("LIBRARIAN")
                .requestMatchers(HttpMethod.POST, "/loans/overdue/notify").hasRole("LIBRARIAN")

                // Viewing all loans and deleting loans is restricted to librarians
                .requestMatchers(HttpMethod.GET, "/loans").hasRole("LIBRARIAN")
                .requestMatchers(HttpMethod.DELETE, "/loans/*").hasRole("LIBRARIAN")

                // Borrowing, returning, and checking individual loans available for students, faculty, and librarians
                .requestMatchers(HttpMethod.POST, "/loans").hasAnyRole("STUDENT", "FACULTY", "LIBRARIAN")
                .requestMatchers(HttpMethod.PUT, "/loans/*/return").hasAnyRole("STUDENT", "FACULTY", "LIBRARIAN")
                .requestMatchers(HttpMethod.GET, "/loans/user/*", "/loans/book/*", "/loans/*").hasAnyRole("STUDENT", "FACULTY", "LIBRARIAN")

                // Admin reservation endpoints restricted strictly to librarians
                .requestMatchers("/reservations/admin/**").hasRole("LIBRARIAN")

                // Reservation management & in-app notifications for authenticated borrowers and librarians
                .requestMatchers(HttpMethod.POST, "/reservations/*", "/reservations/*/pickup").hasAnyRole("STUDENT", "FACULTY", "LIBRARIAN")
                .requestMatchers(HttpMethod.GET, "/reservations/**").hasAnyRole("STUDENT", "FACULTY", "LIBRARIAN")
                .requestMatchers(HttpMethod.PUT, "/reservations/notifications/*/read").hasAnyRole("STUDENT", "FACULTY", "LIBRARIAN")
                .requestMatchers(HttpMethod.DELETE, "/reservations/*").hasAnyRole("STUDENT", "FACULTY", "LIBRARIAN")

                .requestMatchers("/error").permitAll()
                .anyRequest().authenticated()
            )
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((request, response, authException) -> {
                    response.setStatus(jakarta.servlet.http.HttpServletResponse.SC_UNAUTHORIZED);
                    response.setContentType("application/json");
                    response.getWriter().write(String.format(
                        "{\"timestamp\":\"%s\",\"status\":401,\"error\":\"Unauthorized\",\"message\":\"Authentication required\",\"path\":\"%s\"}",
                        LocalDateTime.now(), request.getRequestURI()
                    ));
                })
                .accessDeniedHandler((request, response, accessDeniedException) -> {
                    response.setStatus(jakarta.servlet.http.HttpServletResponse.SC_FORBIDDEN);
                    response.setContentType("application/json");
                    response.getWriter().write(String.format(
                        "{\"timestamp\":\"%s\",\"status\":403,\"error\":\"Forbidden\",\"message\":\"Access denied: insufficient permissions\",\"path\":\"%s\"}",
                        LocalDateTime.now(), request.getRequestURI()
                    ));
                })
            )
            .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
