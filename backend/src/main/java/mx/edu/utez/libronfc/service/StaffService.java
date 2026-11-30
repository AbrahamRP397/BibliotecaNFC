package mx.edu.utez.libronfc.service;

import mx.edu.utez.libronfc.dto.StaffCreateInput;
import mx.edu.utez.libronfc.dto.StaffDto;
import mx.edu.utez.libronfc.dto.StaffUpdateInput;
import mx.edu.utez.libronfc.repository.StaffRepository;
import mx.edu.utez.libronfc.repository.StudentRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

@Service
public class StaffService {
    private final StaffRepository staff;
    private final StudentRepository students;
    private final PasswordEncoder passwords;

    public StaffService(StaffRepository staff, StudentRepository students, PasswordEncoder passwords) {
        this.staff = staff;
        this.students = students;
        this.passwords = passwords;
    }

    public List<StaffDto> list() { return staff.findAll(); }

    @Transactional
    public StaffDto create(StaffCreateInput input) {
        if (input == null) throw badRequest("Completa los datos de la cuenta de personal.");
        String username = normalizeUsername(input.username());
        String name = requireName(input.fullName());
        String role = input.role() == null ? "" : input.role().trim().toUpperCase(Locale.ROOT);
        if (!role.equals("ADMIN") && !role.equals("LIBRARIAN")) throw badRequest("El rol debe ser ADMIN o LIBRARIAN.");
        validatePassword(input.password());
        if (staff.exists(username) || students.exists(username)) throw conflict("El nombre de usuario ya está ocupado por una cuenta de personal o matrícula.");
        try {
            return staff.insert(username, name, role, passwords.encode(input.password()), System.currentTimeMillis());
        } catch (DuplicateKeyException ex) {
            throw conflict("Ya existe una cuenta de personal con ese nombre de usuario.");
        }
    }

    @Transactional
    public StaffDto update(String usernameValue, StaffUpdateInput input) {
        String username = normalizeUsername(usernameValue);
        if (input == null) throw badRequest("No se recibieron cambios para guardar.");
        var current = staff.findByUsername(username).orElseThrow(() -> notFound(username));
        String name = input.fullName() == null ? current.fullName() : requireName(input.fullName());
        boolean active = input.active() == null ? current.active() : input.active();
        String hash = null;
        if (input.newPassword() != null) {
            validatePassword(input.newPassword());
            hash = passwords.encode(input.newPassword());
        }
        if (current.role().equals("ADMIN") && current.active() && !active) {
            staff.lockActiveAdmins();
            if (staff.countActiveAdmins() <= 1) throw conflict("No se puede desactivar al último administrador activo.");
        }
        return staff.update(current.username(), name, active, hash);
    }

    private String normalizeUsername(String value) {
        if (value == null || value.isBlank()) throw badRequest("Escribe un nombre de usuario.");
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if (normalized.length() > 100) throw badRequest("El nombre de usuario no debe exceder 100 caracteres.");
        if (!normalized.matches("[a-z0-9._@+-]+")) throw badRequest("El nombre de usuario solo puede incluir letras, números y . _ @ + -.");
        return normalized;
    }

    private String requireName(String value) {
        if (value == null || value.isBlank()) throw badRequest("Escribe el nombre completo.");
        String name = value.trim();
        if (name.length() > 200) throw badRequest("El nombre completo no debe exceder 200 caracteres.");
        return name;
    }

    private void validatePassword(String value) {
        if (value == null || value.length() < 12) throw badRequest("La contraseña debe tener al menos 12 caracteres.");
        if (value.getBytes(StandardCharsets.UTF_8).length > 72) throw badRequest("La contraseña es demasiado larga para BCrypt.");
    }

    private ResponseStatusException badRequest(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }
    private ResponseStatusException conflict(String message) { return new ResponseStatusException(HttpStatus.CONFLICT, message); }
    private ResponseStatusException notFound(String username) { return new ResponseStatusException(HttpStatus.NOT_FOUND, "No se encontró la cuenta " + username + "."); }
}
