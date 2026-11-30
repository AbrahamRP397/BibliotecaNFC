package mx.edu.utez.libronfc.service;

import mx.edu.utez.libronfc.repository.StaffRepository;
import mx.edu.utez.libronfc.repository.StudentRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Component
public class StaffAccountInitializer implements ApplicationRunner {
    private final StaffRepository staff;
    private final StudentRepository students;
    private final PasswordEncoder passwords;
    private final String adminUsername, adminPassword, librarianUsername, librarianPassword, studentUsername, studentPassword;

    public StaffAccountInitializer(StaffRepository staff, StudentRepository students, PasswordEncoder passwords,
            @Value("${libronfc.bootstrap.admin.username:}") String adminUsername,
            @Value("${libronfc.bootstrap.admin.password:}") String adminPassword,
            @Value("${libronfc.bootstrap.librarian.username:}") String librarianUsername,
            @Value("${libronfc.bootstrap.librarian.password:}") String librarianPassword,
            @Value("${libronfc.bootstrap.student.username:}") String studentUsername,
            @Value("${libronfc.bootstrap.student.password:}") String studentPassword) {
        this.staff = staff; this.students = students; this.passwords = passwords;
        this.adminUsername = adminUsername; this.adminPassword = adminPassword;
        this.librarianUsername = librarianUsername; this.librarianPassword = librarianPassword;
        this.studentUsername = studentUsername; this.studentPassword = studentPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (staff.countAdmins() == 0) {
            if (blank(adminUsername) || blank(adminPassword)) {
                throw new IllegalStateException("No existe ninguna cuenta ADMIN en la base de datos. Para crear la primera, configura LIBRONFC_ADMIN_USERNAME y LIBRONFC_ADMIN_PASSWORD; después esas variables ya no se usan como credenciales.");
            }
            String username = normalize(adminUsername);
            validateBootstrapPassword(adminPassword, "administrador");
            ensureIdentityAvailable(username);
            staff.insertBootstrap(username, "Administrador", "ADMIN", passwords.encode(adminPassword), System.currentTimeMillis());
        }

        if (!blank(librarianUsername) && !blank(librarianPassword) && staff.countRole("LIBRARIAN") == 0) {
            String username = normalize(librarianUsername);
            validateBootstrapPassword(librarianPassword, "bibliotecario");
            ensureIdentityAvailable(username);
            staff.insertBootstrap(username, "Bibliotecario", "LIBRARIAN", passwords.encode(librarianPassword), System.currentTimeMillis());
        }
        if (!blank(studentUsername) && !blank(studentPassword) && !students.exists(studentUsername.trim())) {
            validateBootstrapPassword(studentPassword, "alumno de prueba");
            ensureIdentityAvailable(normalize(studentUsername));
            students.insertBootstrapIfMissing(studentUsername.trim(), "Alumno de prueba", passwords.encode(studentPassword), System.currentTimeMillis());
        }
    }

    private void ensureIdentityAvailable(String username) {
        if (students.exists(username) || staff.exists(username)) {
            throw new IllegalStateException("La cuenta bootstrap '" + username + "' ya está ocupada por otra identidad; corrige las variables bootstrap.");
        }
    }
    private void validateBootstrapPassword(String value, String label) {
        if (value.length() < 12) throw new IllegalStateException("La contraseña bootstrap del " + label + " debe tener al menos 12 caracteres.");
        if (value.getBytes(StandardCharsets.UTF_8).length > 72) throw new IllegalStateException("La contraseña bootstrap del " + label + " excede el límite de BCrypt.");
    }
    private static String normalize(String username) { return username.trim().toLowerCase(Locale.ROOT); }
    private static boolean blank(String value) { return value == null || value.isBlank(); }
}
