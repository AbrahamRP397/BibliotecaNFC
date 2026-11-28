package mx.edu.utez.libronfc.service;

import mx.edu.utez.libronfc.repository.StudentRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class StudentAccountInitializer implements ApplicationRunner {
    private final StudentRepository students;
    private final PasswordEncoder passwordEncoder;
    private final String testMatricula;
    private final String testPassword;

    public StudentAccountInitializer(
            StudentRepository students,
            PasswordEncoder passwordEncoder,
            @Value("${libronfc.auth.student.username}") String testMatricula,
            @Value("${libronfc.auth.student.password}") String testPassword) {
        this.students = students;
        this.passwordEncoder = passwordEncoder;
        this.testMatricula = testMatricula;
        this.testPassword = testPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        students.insertBootstrapIfMissing(testMatricula, "Alumno de prueba", passwordEncoder.encode(testPassword), System.currentTimeMillis());
    }
}
