package mx.edu.utez.libronfc.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

import java.util.Map;

@Configuration
public class SecurityConfig {
    private record AccountCredentials(String encodedPassword, String role) { }

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/api/health").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login").hasAnyRole("ADMIN", "STUDENT")
                        .requestMatchers(HttpMethod.GET, "/api/books", "/api/books/**").hasAnyRole("ADMIN", "STUDENT")
                        .requestMatchers(HttpMethod.POST, "/api/books").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/books/*/tag").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/books/*").hasRole("ADMIN")
                        .requestMatchers("/api/loans", "/api/loans/**").hasAnyRole("ADMIN", "STUDENT")
                        .anyRequest().denyAll())
                .httpBasic(Customizer.withDefaults())
                .build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    UserDetailsService userDetailsService(
            PasswordEncoder encoder,
            @Value("${libronfc.auth.admin.username}") String adminUsername,
            @Value("${libronfc.auth.admin.password}") String adminPassword,
            @Value("${libronfc.auth.student.username}") String studentUsername,
            @Value("${libronfc.auth.student.password}") String studentPassword) {
        requireConfigured("libronfc.auth.admin.username", adminUsername);
        requireConfigured("libronfc.auth.admin.password", adminPassword);
        requireConfigured("libronfc.auth.student.username", studentUsername);
        requireConfigured("libronfc.auth.student.password", studentPassword);
        if (adminUsername.trim().equalsIgnoreCase(studentUsername.trim())) {
            throw new IllegalStateException("La cuenta de administrador y la de alumno deben tener usuarios distintos.");
        }
        if (adminPassword.length() < 12 || studentPassword.length() < 12) {
            throw new IllegalStateException("Las contraseñas de prueba deben tener al menos 12 caracteres.");
        }
        if (adminPassword.equals(studentPassword)) {
            throw new IllegalStateException("La cuenta de administrador y la de alumno deben usar contraseñas distintas.");
        }

        Map<String, AccountCredentials> accounts = Map.of(
                adminUsername.trim(), new AccountCredentials(encoder.encode(adminPassword), "ADMIN"),
                studentUsername.trim(), new AccountCredentials(encoder.encode(studentPassword), "STUDENT"));
        return username -> {
            AccountCredentials account = accounts.get(username);
            if (account == null) throw new UsernameNotFoundException("Credenciales inválidas.");
            return org.springframework.security.core.userdetails.User.withUsername(username)
                    .password(account.encodedPassword()).roles(account.role()).build();
        };
    }

    private static void requireConfigured(String key, String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Falta configurar la variable de autenticación " + key + ".");
        }
    }
}
