package mx.edu.utez.libronfc.config;

import mx.edu.utez.libronfc.repository.StudentAccount;
import mx.edu.utez.libronfc.repository.StudentRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

import java.nio.charset.StandardCharsets;

@Configuration
public class SecurityConfig {
    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/api/health").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login").hasAnyRole("ADMIN", "STUDENT")
                        .requestMatchers("/api/students/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/books/*/image").hasAnyRole("ADMIN", "STUDENT")
                        .requestMatchers(HttpMethod.PUT, "/api/books/*/image").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/books/*/image").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/books", "/api/books/**").hasAnyRole("ADMIN", "STUDENT")
                        .requestMatchers(HttpMethod.POST, "/api/books").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/books/*").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/books/*/tag").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/books/*").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/loans", "/api/loans/**").hasAnyRole("ADMIN", "STUDENT")
                        .requestMatchers(HttpMethod.POST, "/api/loans").hasRole("STUDENT")
                        .requestMatchers(HttpMethod.POST, "/api/loans/return").hasRole("STUDENT")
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
            StudentRepository students,
            @Value("${libronfc.auth.admin.username}") String adminUsername,
            @Value("${libronfc.auth.admin.password}") String adminPassword,
            @Value("${libronfc.auth.student.username}") String bootstrapStudentUsername,
            @Value("${libronfc.auth.student.password}") String bootstrapStudentPassword) {
        requireConfigured("libronfc.auth.admin.username", adminUsername);
        requireConfigured("libronfc.auth.admin.password", adminPassword);
        requireConfigured("libronfc.auth.student.username", bootstrapStudentUsername);
        requireConfigured("libronfc.auth.student.password", bootstrapStudentPassword);
        if (adminUsername.trim().equalsIgnoreCase(bootstrapStudentUsername.trim())) {
            throw new IllegalStateException("La cuenta de administrador y la de alumno deben tener usuarios distintos.");
        }
        if (adminPassword.length() < 12 || bootstrapStudentPassword.length() < 12) {
            throw new IllegalStateException("Las contraseñas de prueba deben tener al menos 12 caracteres.");
        }
        if (adminPassword.equals(bootstrapStudentPassword)) {
            throw new IllegalStateException("La cuenta de administrador y la de alumno deben usar contraseñas distintas.");
        }

        String normalizedAdminUsername = adminUsername.trim();
        String encodedAdminPassword = encoder.encode(adminPassword);
        return username -> {
            if (username.equalsIgnoreCase(normalizedAdminUsername)) {
                return User.withUsername(normalizedAdminUsername).password(encodedAdminPassword).roles("ADMIN").build();
            }
            StudentAccount account = students.findAccount(username)
                    .orElseThrow(() -> new UsernameNotFoundException("Credenciales inválidas."));
            return User.withUsername(account.matricula())
                    .password(account.passwordHash())
                    .roles("STUDENT")
                    .disabled(!account.active())
                    .build();
        };
    }

    private static void requireConfigured(String key, String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Falta configurar la variable de autenticación " + key + ".");
        }
    }
}
