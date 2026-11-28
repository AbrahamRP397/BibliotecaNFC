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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
    void studentCannotReturnAnotherStudentsActiveLoan() throws Exception {
        mockMvc.perform(post("/api/loans")
                        .header(HttpHeaders.AUTHORIZATION, adminAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":1,\"borrowerId\":\"OTRA-MATRICULA\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/loans/return")
                        .header(HttpHeaders.AUTHORIZATION, studentAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\":1}"))
                .andExpect(status().isForbidden());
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
