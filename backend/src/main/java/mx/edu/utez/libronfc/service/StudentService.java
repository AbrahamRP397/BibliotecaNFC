package mx.edu.utez.libronfc.service;

import mx.edu.utez.libronfc.dto.StudentDto;
import mx.edu.utez.libronfc.dto.StudentInput;
import mx.edu.utez.libronfc.dto.StudentUpdateInput;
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

@Service
public class StudentService {
    private final StudentRepository repository;
    private final StaffRepository staff;
    private final PasswordEncoder passwordEncoder;

    public StudentService(StudentRepository repository, StaffRepository staff, PasswordEncoder passwordEncoder) {
        this.repository = repository;
        this.staff = staff;
        this.passwordEncoder = passwordEncoder;
    }

    public List<StudentDto> list(String query) {
        return repository.findAll(query);
    }

    public StudentDto get(String matricula) {
        return repository.findByMatricula(requireMatricula(matricula))
                .orElseThrow(() -> notFound(matricula));
    }

    @Transactional
    public StudentDto create(StudentInput input) {
        if (input == null) throw badRequest("Completa los datos del alumno.");
        String matricula = requireMatricula(input.matricula());
        String fullName = requireName(input.fullName());
        validatePassword(input.password());
        if (repository.exists(matricula) || staff.exists(matricula)) throw new ResponseStatusException(HttpStatus.CONFLICT, "La matrícula ya está ocupada por otra cuenta.");
        try {
            return repository.insert(matricula, fullName, passwordEncoder.encode(input.password()), System.currentTimeMillis());
        } catch (DuplicateKeyException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya existe un alumno con esa matrícula.", ex);
        }
    }

    @Transactional
    public StudentDto update(String matriculaValue, StudentUpdateInput input) {
        String matricula = requireMatricula(matriculaValue);
        if (input == null) throw badRequest("No se recibieron cambios para guardar.");
        StudentDto current = repository.findByMatricula(matricula).orElseThrow(() -> notFound(matricula));
        String fullName = input.fullName() == null ? current.fullName() : requireName(input.fullName());
        boolean active = input.active() == null ? current.active() : input.active();
        if (!active) ensureNoActiveLoans(current);
        String passwordHash = null;
        if (input.newPassword() != null && !input.newPassword().isBlank()) {
            validatePassword(input.newPassword());
            passwordHash = passwordEncoder.encode(input.newPassword());
        }
        return repository.update(matricula, fullName, active, passwordHash);
    }

    @Transactional
    public void deactivate(String matriculaValue) {
        String matricula = requireMatricula(matriculaValue);
        StudentDto current = repository.findByMatricula(matricula).orElseThrow(() -> notFound(matricula));
        ensureNoActiveLoans(current);
        repository.update(matricula, current.fullName(), false, null);
    }

    private void ensureNoActiveLoans(StudentDto student) {
        if (student.activeLoanCount() > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No se puede desactivar: tiene " + student.activeLoanCount()
                            + " préstamo(s) pendiente(s). Primero registra la devolución.");
        }
    }

    private String requireMatricula(String value) {
        if (value == null || value.isBlank()) throw badRequest("Escribe la matrícula del alumno.");
        String result = value.trim();
        if (result.length() > 100) throw badRequest("La matrícula no debe exceder 100 caracteres.");
        return result;
    }

    private String requireName(String value) {
        if (value == null || value.isBlank()) throw badRequest("Escribe el nombre completo del alumno.");
        String result = value.trim();
        if (result.length() > 200) throw badRequest("El nombre no debe exceder 200 caracteres.");
        return result;
    }

    private void validatePassword(String password) {
        if (password == null || password.length() < 12) throw badRequest("La contraseña debe tener al menos 12 caracteres.");
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) throw badRequest("La contraseña es demasiado larga.");
    }

    private ResponseStatusException notFound(String matricula) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "No se encontró al alumno " + matricula + ".");
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
