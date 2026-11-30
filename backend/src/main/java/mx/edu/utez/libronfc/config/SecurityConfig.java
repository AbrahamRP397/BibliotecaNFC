package mx.edu.utez.libronfc.config;

import mx.edu.utez.libronfc.repository.StaffAccount;
import mx.edu.utez.libronfc.repository.StaffRepository;
import mx.edu.utez.libronfc.repository.StudentAccount;
import mx.edu.utez.libronfc.repository.StudentRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

import java.util.Locale;

@Configuration
public class SecurityConfig {
    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http) throws Exception {
        return http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/api/health").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login").hasAnyRole("ADMIN", "LIBRARIAN", "STUDENT")
                        .requestMatchers("/api/staff/**").hasRole("ADMIN")
                        .requestMatchers("/api/students/**").hasAnyRole("ADMIN", "LIBRARIAN")
                        .requestMatchers(HttpMethod.GET, "/api/books/*/copies").hasAnyRole("ADMIN", "LIBRARIAN")
                        .requestMatchers(HttpMethod.GET, "/api/books/**", "/api/copies/**").hasAnyRole("ADMIN", "LIBRARIAN", "STUDENT")
                        .requestMatchers(HttpMethod.POST, "/api/books", "/api/books/*/copies").hasAnyRole("ADMIN", "LIBRARIAN")
                        .requestMatchers(HttpMethod.PUT, "/api/books/*/image", "/api/books/*/tag", "/api/books/*", "/api/copies/*/tag").hasAnyRole("ADMIN", "LIBRARIAN")
                        .requestMatchers(HttpMethod.DELETE, "/api/books/*/image", "/api/books/*", "/api/copies/*").hasAnyRole("ADMIN", "LIBRARIAN")
                        .requestMatchers(HttpMethod.GET, "/api/loans", "/api/loans/**").hasAnyRole("ADMIN", "LIBRARIAN", "STUDENT")
                        .requestMatchers(HttpMethod.POST, "/api/loans").hasRole("STUDENT")
                        .requestMatchers(HttpMethod.POST, "/api/loans/return").hasRole("LIBRARIAN")
                        .anyRequest().denyAll())
                .httpBasic(Customizer.withDefaults()).build();
    }

    @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }

    @Bean
    UserDetailsService userDetailsService(StaffRepository staff, StudentRepository students) {
        return username -> {
            String normalized = username.trim().toLowerCase(Locale.ROOT);
            StaffAccount staffAccount = staff.findAccount(normalized).orElse(null);
            if (staffAccount != null) {
                return User.withUsername(staffAccount.username()).password(staffAccount.passwordHash())
                        .roles(staffAccount.role()).disabled(!staffAccount.active()).build();
            }
            StudentAccount student = students.findAccount(username).orElseThrow(() -> new UsernameNotFoundException("Credenciales inválidas."));
            return User.withUsername(student.matricula()).password(student.passwordHash()).roles("STUDENT").disabled(!student.active()).build();
        };
    }
}
