package mx.edu.utez.libronfc;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SecurityApiTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserDetailsService userDetailsService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private Environment environment;

    @Test
    void testAccountUsesBcryptEncodedPassword() {
        String encodedPassword = userDetailsService.loadUserByUsername(studentUsername()).getPassword();
        assertTrue(passwordEncoder.matches(studentPassword(), encodedPassword));
    }

    @Test
    void loginAcceptsValidCredentialsAndRejectsInvalidCredentials() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .header(HttpHeaders.AUTHORIZATION, studentAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"" + studentUsername() + "\",\"role\":\"STUDENT\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(studentUsername()))
                .andExpect(jsonPath("$.role").value("STUDENT"))
                .andExpect(jsonPath("$.authenticated").value(true));

        mockMvc.perform(post("/api/auth/login")
                        .header(HttpHeaders.AUTHORIZATION, basic(studentUsername(), "wrong-password"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"" + studentUsername() + "\",\"role\":\"STUDENT\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedRoutesRequireAuthenticationAndAdminRoleForBookWrites() throws Exception {
        mockMvc.perform(get("/api/books"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/books")
                        .header(HttpHeaders.AUTHORIZATION, studentAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"No permitido\",\"author\":\"Autor\",\"category\":\"Prueba\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/books")
                        .header(HttpHeaders.AUTHORIZATION, adminAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Libro de prueba\",\"author\":\"Autor\",\"category\":\"Prueba\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void studentCannotImpersonateAnotherBorrowerOrReadTheirHistory() throws Exception {
        String studentAuth = studentAuthorization();

        mockMvc.perform(get("/api/loans").param("borrowerId", "OTRA-MATRICULA")
                        .header(HttpHeaders.AUTHORIZATION, studentAuth))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/loans")
                        .header(HttpHeaders.AUTHORIZATION, studentAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":1,\"borrowerId\":\"OTRA-MATRICULA\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void administratorCannotBorrowOrReturnBooks() throws Exception {
        mockMvc.perform(post("/api/loans")
                        .header(HttpHeaders.AUTHORIZATION, adminAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":1,\"borrowerId\":\"OTRA-MATRICULA\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/loans")
                        .header(HttpHeaders.AUTHORIZATION, studentAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":1,\"borrowerId\":\"" + studentUsername() + "\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/loans/return")
                        .header(HttpHeaders.AUTHORIZATION, adminAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":1}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void onlyAdminCanManageStudentsAndCreatedAccountsCanAuthenticate() throws Exception {
        String studentPassword = "StudentNewPass_2026!";
        String createStudent = "{\"matricula\":\"S200100\",\"fullName\":\"Alumna de prueba\",\"password\":\"" + studentPassword + "\"}";

        mockMvc.perform(get("/api/students").header(HttpHeaders.AUTHORIZATION, studentAuthorization()))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/students")
                        .header(HttpHeaders.AUTHORIZATION, adminAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createStudent))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.matricula").value("S200100"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        mockMvc.perform(post("/api/auth/login")
                        .header(HttpHeaders.AUTHORIZATION, basic("S200100", studentPassword))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"S200100\",\"role\":\"STUDENT\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/students").header(HttpHeaders.AUTHORIZATION, adminAuthorization()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.matricula == 'S200100')]" ).exists());

        String changedPassword = "StudentChangedPass_2026!";
        mockMvc.perform(put("/api/students/S200100")
                        .header(HttpHeaders.AUTHORIZATION, adminAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Alumna actualizada\",\"active\":true,\"newPassword\":\"" + changedPassword + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Alumna actualizada"));

        mockMvc.perform(delete("/api/students/S200100").header(HttpHeaders.AUTHORIZATION, adminAuthorization()))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/auth/login")
                        .header(HttpHeaders.AUTHORIZATION, basic("S200100", changedPassword))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"S200100\",\"role\":\"STUDENT\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void deleteAndPutCannotDeactivateStudentWithActiveLoan() throws Exception {
        String matricula = "S200102";
        String password = "StudentNewPass_2026!";
        String studentAuth = basic(matricula, password);
        mockMvc.perform(post("/api/students")
                        .header(HttpHeaders.AUTHORIZATION, adminAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"matricula\":\"" + matricula + "\",\"fullName\":\"Alumno con préstamo\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/loans")
                        .header(HttpHeaders.AUTHORIZATION, studentAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":1}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/students/" + matricula)
                        .header(HttpHeaders.AUTHORIZATION, adminAuthorization()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeLoanCount").value(1));

        mockMvc.perform(delete("/api/students/" + matricula)
                        .header(HttpHeaders.AUTHORIZATION, adminAuthorization()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("No se puede desactivar: tiene 1 préstamo(s) pendiente(s). Primero registra la devolución."));

        mockMvc.perform(put("/api/students/" + matricula)
                        .header(HttpHeaders.AUTHORIZATION, adminAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("No se puede desactivar: tiene 1 préstamo(s) pendiente(s). Primero registra la devolución."));
    }

    @Test
    void putCanDeactivateStudentWithoutActiveLoans() throws Exception {
        String matricula = "S200101";
        mockMvc.perform(post("/api/students")
                        .header(HttpHeaders.AUTHORIZATION, adminAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"matricula\":\"" + matricula + "\",\"fullName\":\"Alumno sin préstamos\",\"password\":\"StudentNewPass_2026!\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.activeLoanCount").value(0));

        mockMvc.perform(put("/api/students/" + matricula)
                        .header(HttpHeaders.AUTHORIZATION, adminAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void loginCannotClaimDifferentIdentityOrRoleThanAuthenticatedAccount() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .header(HttpHeaders.AUTHORIZATION, studentAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"OTRA-MATRICULA\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
    }

    private String basic(String username, String password) {
        String credentials = username + ":" + password;
        return "Basic " + Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
    }

    private String studentUsername() {
        return environment.getRequiredProperty("libronfc.auth.student.username");
    }

    private String studentPassword() {
        return environment.getRequiredProperty("libronfc.auth.student.password");
    }

    private String studentAuthorization() {
        return basic(studentUsername(), studentPassword());
    }

    private String adminAuthorization() {
        return basic(environment.getRequiredProperty("libronfc.auth.admin.username"),
                environment.getRequiredProperty("libronfc.auth.admin.password"));
    }
}
