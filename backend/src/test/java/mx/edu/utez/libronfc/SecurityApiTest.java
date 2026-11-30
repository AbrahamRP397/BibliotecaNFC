package mx.edu.utez.libronfc;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import mx.edu.utez.libronfc.service.StaffAccountInitializer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SecurityApiTest {
    @Autowired private MockMvc mockMvc;
    @Autowired private UserDetailsService userDetailsService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private Environment environment;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private StaffAccountInitializer accountInitializer;

    @Test
    void configuredStudentPasswordUsesBcrypt() {
        String encodedPassword = userDetailsService.loadUserByUsername(studentUsername()).getPassword();
        assertTrue(passwordEncoder.matches(studentPassword(), encodedPassword));
    }

    @Test
    void singleLoginInfersStudentAdminAndLibrarianWithoutRoleField() throws Exception {
        mockMvc.perform(post("/api/auth/login").header(HttpHeaders.AUTHORIZATION, studentAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"identifier\":\"" + studentUsername() + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.userId").value(studentUsername()))
                .andExpect(jsonPath("$.role").value("STUDENT")).andExpect(jsonPath("$.authenticated").value(true));
        mockMvc.perform(post("/api/auth/login").header(HttpHeaders.AUTHORIZATION, adminAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"identifier\":\"test-admin\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("ADMIN"));
        mockMvc.perform(post("/api/auth/login").header(HttpHeaders.AUTHORIZATION, librarianAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"identifier\":\"test-librarian\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("LIBRARIAN"));
        mockMvc.perform(post("/api/auth/login").header(HttpHeaders.AUTHORIZATION, basic(studentUsername(), "wrong-password"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"identifier\":\"" + studentUsername() + "\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/login").header(HttpHeaders.AUTHORIZATION, studentAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"identifier\":\"SOMEONE-ELSE\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/auth/login").header(HttpHeaders.AUTHORIZATION, studentAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"identifier\":\"" + studentUsername() + "\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void librarianCanManageCatalogWhileStudentsCannotWrite() throws Exception {
        mockMvc.perform(get("/api/books")).andExpect(status().isUnauthorized());
        for (String auth : new String[]{studentAuthorization(), librarianAuthorization(), adminAuthorization()}) {
            mockMvc.perform(get("/api/books").header(HttpHeaders.AUTHORIZATION, auth)).andExpect(status().isOk());
        }
        mockMvc.perform(post("/api/books").header(HttpHeaders.AUTHORIZATION, studentAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"No\",\"author\":\"Autor\",\"category\":\"Prueba\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/books").header(HttpHeaders.AUTHORIZATION, librarianAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Libro bibliotecario\",\"author\":\"Autor\",\"category\":\"Prueba\"}"))
                .andExpect(status().isCreated());
        long bookId = jdbc.queryForObject("SELECT id FROM books WHERE title = ?", Long.class, "Libro bibliotecario");
        mockMvc.perform(put("/api/books/" + bookId).header(HttpHeaders.AUTHORIZATION, librarianAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Libro actualizado\",\"author\":\"Autora\",\"category\":\"Prueba\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Libro actualizado"));
        mockMvc.perform(put("/api/books/" + bookId).header(HttpHeaders.AUTHORIZATION, studentAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"No\",\"author\":\"Autor\",\"category\":\"Prueba\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/books/" + bookId + "/copies").header(HttpHeaders.AUTHORIZATION, librarianAuthorization()))
                .andExpect(status().isCreated());
        long copyId = jdbc.queryForObject("SELECT MAX(id) FROM book_copies WHERE book_id = ?", Long.class, bookId);
        mockMvc.perform(get("/api/books/" + bookId + "/copies").header(HttpHeaders.AUTHORIZATION, librarianAuthorization()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].copyId").exists());
        mockMvc.perform(post("/api/books/" + bookId + "/copies").header(HttpHeaders.AUTHORIZATION, studentAuthorization()))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/copies/" + copyId + "/tag").header(HttpHeaders.AUTHORIZATION, studentAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"tagPayload\":\"EJEMPLAR:" + copyId + "\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/copies/" + copyId + "/tag").header(HttpHeaders.AUTHORIZATION, librarianAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"tagPayload\":\"EJEMPLAR:" + copyId + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.tagPayload").value("EJEMPLAR:" + copyId));
        mockMvc.perform(put("/api/books/" + bookId + "/tag").header(HttpHeaders.AUTHORIZATION, librarianAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"tagPayload\":\"LIBRO:" + bookId + "\"}"))
                .andExpect(status().isOk());

        MockMultipartFile cover = new MockMultipartFile("file", "cover.png", "image/png",
                Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR4nGNgYGD4DwABBAEAX+XDSwAAAABJRU5ErkJggg=="));
        mockMvc.perform(multipart("/api/books/" + bookId + "/image").file(cover)
                        .header(HttpHeaders.AUTHORIZATION, librarianAuthorization()).with(request -> { request.setMethod("PUT"); return request; }))
                .andExpect(status().isOk());
        mockMvc.perform(multipart("/api/books/" + bookId + "/image").file(cover)
                        .header(HttpHeaders.AUTHORIZATION, studentAuthorization()).with(request -> { request.setMethod("PUT"); return request; }))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/books/" + bookId + "/image").header(HttpHeaders.AUTHORIZATION, studentAuthorization()))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/books/" + bookId + "/image").header(HttpHeaders.AUTHORIZATION, librarianAuthorization()))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/copies/" + copyId).header(HttpHeaders.AUTHORIZATION, studentAuthorization()))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/copies/" + copyId).header(HttpHeaders.AUTHORIZATION, librarianAuthorization()))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/books/" + bookId).header(HttpHeaders.AUTHORIZATION, studentAuthorization()))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/books/" + bookId).header(HttpHeaders.AUTHORIZATION, librarianAuthorization()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/students").header(HttpHeaders.AUTHORIZATION, librarianAuthorization()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/students").header(HttpHeaders.AUTHORIZATION, adminAuthorization()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/students").header(HttpHeaders.AUTHORIZATION, studentAuthorization())).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/students").header(HttpHeaders.AUTHORIZATION, studentAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"matricula\":\"S200199\",\"fullName\":\"No\",\"password\":\"SecretPass_2026!\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void studentCannotImpersonateAnotherBorrowerOrReadTheirHistory() throws Exception {
        mockMvc.perform(get("/api/loans").param("borrowerId", "OTHER-STUDENT").header(HttpHeaders.AUTHORIZATION, studentAuthorization()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/loans").header(HttpHeaders.AUTHORIZATION, studentAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"bookId\":1,\"borrowerId\":\"OTHER-STUDENT\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void studentRequestsLoanAndOnlyLibrarianCanReturnByBookIdWithBorrowerAndReceiverAudit() throws Exception {
        mockMvc.perform(post("/api/loans").header(HttpHeaders.AUTHORIZATION, adminAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"bookId\":1}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/loans").header(HttpHeaders.AUTHORIZATION, librarianAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"bookId\":1}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/loans").header(HttpHeaders.AUTHORIZATION, studentAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"bookId\":1}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/loans/return").header(HttpHeaders.AUTHORIZATION, studentAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"bookId\":1}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/loans/return").header(HttpHeaders.AUTHORIZATION, adminAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"bookId\":1}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/loans/return").header(HttpHeaders.AUTHORIZATION, librarianAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"bookId\":1}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.borrowerId").value(studentUsername()))
                .andExpect(jsonPath("$.returnedBy").value("test-librarian"))
                .andExpect(jsonPath("$.conditionStatus").value("GOOD"))
                .andExpect(jsonPath("$.returnedAtMillis").isNumber());
        mockMvc.perform(get("/api/books/1").header(HttpHeaders.AUTHORIZATION, studentAuthorization()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.available").value(true));
        mockMvc.perform(get("/api/loans").header(HttpHeaders.AUTHORIZATION, librarianAuthorization()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.bookId == 1)].returnedBy").value("test-librarian"));
    }

    @Test
    void adminCannotRequestOrReturnACopyAndCopyCatalogHasRoleRules() throws Exception {
        long copyId = jdbc.queryForObject("SELECT MIN(id) FROM book_copies WHERE retired = FALSE", Long.class);
        mockMvc.perform(post("/api/loans").header(HttpHeaders.AUTHORIZATION, adminAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"copyId\":" + copyId + "}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/loans/return").header(HttpHeaders.AUTHORIZATION, adminAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"copyId\":" + copyId + "}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/books/1/copies").header(HttpHeaders.AUTHORIZATION, studentAuthorization()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/books/1/copies").header(HttpHeaders.AUTHORIZATION, librarianAuthorization()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/books/1/copies").header(HttpHeaders.AUTHORIZATION, librarianAuthorization()))
                .andExpect(status().isCreated());
    }

    @Test
    void librarianReturnByCopyIdRequiresValidDamageDescriptionAndAuditsIt() throws Exception {
        long copyId = jdbc.queryForObject("SELECT MIN(id) FROM book_copies WHERE retired = FALSE", Long.class);
        mockMvc.perform(post("/api/loans").header(HttpHeaders.AUTHORIZATION, studentAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"copyId\":" + copyId + "}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.copyId").value(copyId));
        mockMvc.perform(post("/api/loans/return").header(HttpHeaders.AUTHORIZATION, librarianAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"copyId\":" + copyId + "}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/loans/return").header(HttpHeaders.AUTHORIZATION, librarianAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"copyId\":" + copyId + ",\"conditionStatus\":\"LOST\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/loans/return").header(HttpHeaders.AUTHORIZATION, librarianAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"copyId\":" + copyId + ",\"conditionStatus\":\"DAMAGED\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/loans/return").header(HttpHeaders.AUTHORIZATION, librarianAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"copyId\":" + copyId + ",\"conditionStatus\":\"DAMAGED\",\"observations\":\"Manchado y maltratado\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.copyId").value(copyId))
                .andExpect(jsonPath("$.borrowerId").value(studentUsername()))
                .andExpect(jsonPath("$.returnedBy").value("test-librarian"))
                .andExpect(jsonPath("$.conditionStatus").value("DAMAGED"))
                .andExpect(jsonPath("$.observations").value("Manchado y maltratado"));
    }

    @Test
    void librarianCanManageStudentsAndNewStudentsAuthenticateWithoutSelectingRole() throws Exception {
        String newPassword = "StudentNewPass_2026!";
        String create = "{\"matricula\":\"S200100\",\"fullName\":\"Alumna de prueba\",\"password\":\"" + newPassword + "\"}";
        mockMvc.perform(post("/api/students").header(HttpHeaders.AUTHORIZATION, librarianAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content(create))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.matricula").value("S200100"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        mockMvc.perform(get("/api/students/S200100").header(HttpHeaders.AUTHORIZATION, librarianAuthorization()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.fullName").value("Alumna de prueba"));
        mockMvc.perform(get("/api/students").param("query", "S200100").header(HttpHeaders.AUTHORIZATION, librarianAuthorization()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].matricula").value("S200100"));
        mockMvc.perform(post("/api/students").header(HttpHeaders.AUTHORIZATION, librarianAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content(create)).andExpect(status().isConflict());
        mockMvc.perform(post("/api/auth/login").header(HttpHeaders.AUTHORIZATION, basic("S200100", newPassword))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"identifier\":\"S200100\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("STUDENT"));
        String changedPassword = "StudentChangedPass_2026!";
        mockMvc.perform(put("/api/students/S200100").header(HttpHeaders.AUTHORIZATION, librarianAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Alumna actualizada\",\"active\":true,\"newPassword\":\"" + changedPassword + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.fullName").value("Alumna actualizada"));
        mockMvc.perform(put("/api/students/S200100").header(HttpHeaders.AUTHORIZATION, studentAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"fullName\":\"No\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/students/S200100").header(HttpHeaders.AUTHORIZATION, studentAuthorization())).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/students/S200100").header(HttpHeaders.AUTHORIZATION, librarianAuthorization())).andExpect(status().isNoContent());
        mockMvc.perform(post("/api/auth/login").header(HttpHeaders.AUTHORIZATION, basic("S200100", changedPassword))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"identifier\":\"S200100\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void cannotDeactivateStudentWithActiveLoanButCanDeactivateStudentWithoutLoans() throws Exception {
        String matricula = "S200102";
        String password = "StudentNewPass_2026!";
        mockMvc.perform(post("/api/students").header(HttpHeaders.AUTHORIZATION, adminAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"matricula\":\"" + matricula + "\",\"fullName\":\"Alumno con préstamo\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/loans").header(HttpHeaders.AUTHORIZATION, basic(matricula, password))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"bookId\":1}"))
                .andExpect(status().isCreated());
        mockMvc.perform(delete("/api/students/" + matricula).header(HttpHeaders.AUTHORIZATION, librarianAuthorization()))
                .andExpect(status().isConflict());
        mockMvc.perform(put("/api/students/" + matricula).header(HttpHeaders.AUTHORIZATION, librarianAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/students").header(HttpHeaders.AUTHORIZATION, adminAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"matricula\":\"S200101\",\"fullName\":\"Alumno sin préstamos\",\"password\":\"StudentNewPass_2026!\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(put("/api/students/S200101").header(HttpHeaders.AUTHORIZATION, librarianAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void adminCanCreateMultipleStaffAccountsAndLoginInfersPersistedRoles() throws Exception {
        String adminPassword = "SecondAdminPass_2026!";
        mockMvc.perform(post("/api/staff").header(HttpHeaders.AUTHORIZATION, adminAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"  AdminTwo \",\"fullName\":\"Segundo administrador\",\"role\":\"ADMIN\",\"password\":\"" + adminPassword + "\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.username").value("admintwo"))
                .andExpect(jsonPath("$.role").value("ADMIN")).andExpect(jsonPath("$.passwordHash").doesNotExist());
        String librarianPassword = "SecondLibrarianPass_2026!";
        mockMvc.perform(post("/api/staff").header(HttpHeaders.AUTHORIZATION, adminAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"librarian2\",\"fullName\":\"Segundo bibliotecario\",\"role\":\"LIBRARIAN\",\"password\":\"" + librarianPassword + "\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.role").value("LIBRARIAN"));

        mockMvc.perform(post("/api/auth/login").header(HttpHeaders.AUTHORIZATION, basic("ADMINTWO", adminPassword))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"identifier\":\"admintwo\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("ADMIN"));
        mockMvc.perform(post("/api/auth/login").header(HttpHeaders.AUTHORIZATION, basic("librarian2", librarianPassword))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"identifier\":\"librarian2\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("LIBRARIAN"));
        mockMvc.perform(get("/api/staff").header(HttpHeaders.AUTHORIZATION, adminAuthorization()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.username == 'admintwo')].passwordHash").doesNotExist());

        mockMvc.perform(put("/api/staff/librarian2").header(HttpHeaders.AUTHORIZATION, adminAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Bibliotecario actualizado\",\"active\":true,\"newPassword\":\"LibrarianChangedPass_2026!\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("LIBRARIAN"))
                .andExpect(jsonPath("$.username").value("librarian2"));
        mockMvc.perform(put("/api/staff/librarian2").header(HttpHeaders.AUTHORIZATION, librarianAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"fullName\":\"No\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void onlyAdminsCanReadOrCreateStaffAndStudentCannotCreateStaff() throws Exception {
        String request = "{\"username\":\"forbidden\",\"fullName\":\"No permitido\",\"role\":\"LIBRARIAN\",\"password\":\"ForbiddenPass_2026!\"}";
        mockMvc.perform(get("/api/staff").header(HttpHeaders.AUTHORIZATION, librarianAuthorization())).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/staff").header(HttpHeaders.AUTHORIZATION, librarianAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content(request)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/staff").header(HttpHeaders.AUTHORIZATION, studentAuthorization())).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/staff").header(HttpHeaders.AUTHORIZATION, studentAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content(request)).andExpect(status().isForbidden());
    }

    @Test
    void staffAndStudentIdentitiesCannotShareAUsername() throws Exception {
        mockMvc.perform(post("/api/staff").header(HttpHeaders.AUTHORIZATION, adminAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\" tst2026001 \",\"fullName\":\"Duplicado\",\"role\":\"ADMIN\",\"password\":\"AnotherAdminPass_2026!\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/students").header(HttpHeaders.AUTHORIZATION, adminAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"matricula\":\"TEST-ADMIN\",\"fullName\":\"Duplicado\",\"password\":\"AnotherStudentPass_2026!\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void bootstrapDoesNotOverwriteSavedAccountsOrReactivateDeactivatedStaff() throws Exception {
        mockMvc.perform(put("/api/staff/test-librarian").header(HttpHeaders.AUTHORIZATION, adminAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        String replacementHash = passwordEncoder.encode("BootstrapShouldNotReplace_2026!");
        jdbc.update("UPDATE staff_accounts SET full_name = ?, password_hash = ? WHERE username = ?", "Renombrado manualmente", replacementHash, "test-admin");
        accountInitializer.run(new DefaultApplicationArguments());
        assertTrue(passwordEncoder.matches("BootstrapShouldNotReplace_2026!", jdbc.queryForObject(
                "SELECT password_hash FROM staff_accounts WHERE username = ?", String.class, "test-admin")));
        mockMvc.perform(get("/api/books").header(HttpHeaders.AUTHORIZATION, librarianAuthorization())).andExpect(status().isUnauthorized());
        assertTrue(!jdbc.queryForObject("SELECT active FROM staff_accounts WHERE username = ?", Boolean.class, "test-librarian"));
        assertTrue("Renombrado manualmente".equals(jdbc.queryForObject("SELECT full_name FROM staff_accounts WHERE username = ?", String.class, "test-admin")));
    }

    @Test
    void cannotDeactivateTheLastActiveAdministrator() throws Exception {
        mockMvc.perform(put("/api/staff/test-admin").header(HttpHeaders.AUTHORIZATION, adminAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/staff").header(HttpHeaders.AUTHORIZATION, adminAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"second-admin\",\"fullName\":\"Segundo\",\"role\":\"ADMIN\",\"password\":\"SecondAdminPass_2026!\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(put("/api/staff/test-admin").header(HttpHeaders.AUTHORIZATION, adminAuthorization())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        mockMvc.perform(put("/api/staff/second-admin").header(HttpHeaders.AUTHORIZATION, basic("second-admin", "SecondAdminPass_2026!"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isConflict());
    }

    private String basic(String username, String password) {
        String credentials = username + ":" + password;
        return "Basic " + Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
    }

    private String studentUsername() { return environment.getRequiredProperty("libronfc.bootstrap.student.username"); }
    private String studentPassword() { return environment.getRequiredProperty("libronfc.bootstrap.student.password"); }
    private String studentAuthorization() { return basic(studentUsername(), studentPassword()); }
    private String adminAuthorization() {
        return basic(environment.getRequiredProperty("libronfc.bootstrap.admin.username"), environment.getRequiredProperty("libronfc.bootstrap.admin.password"));
    }
    private String librarianAuthorization() {
        return basic(environment.getRequiredProperty("libronfc.bootstrap.librarian.username"), environment.getRequiredProperty("libronfc.bootstrap.librarian.password"));
    }
}
