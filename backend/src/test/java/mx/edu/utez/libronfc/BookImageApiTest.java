package mx.edu.utez.libronfc;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BookImageApiTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private Environment environment;

    @Test
    void adminUploadsAndBothRolesCanRetrieveImageWithItsContentType() throws Exception {
        byte[] png = makeImage("png");
        mockMvc.perform(upload(1, new MockMultipartFile("file", "cover.png", "image/png", png), adminAuthorization()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.image_data").doesNotExist());

        mockMvc.perform(get("/api/books/1/image").header(HttpHeaders.AUTHORIZATION, adminAuthorization()))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(content().bytes(png));
        mockMvc.perform(get("/api/books/1/image").header(HttpHeaders.AUTHORIZATION, studentAuthorization()))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(content().bytes(png));
        mockMvc.perform(get("/api/books").header(HttpHeaders.AUTHORIZATION, adminAuthorization()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].image_data").doesNotExist());
    }

    @Test
    void studentCannotUploadBookImage() throws Exception {
        mockMvc.perform(upload(1, new MockMultipartFile("file", "cover.png", "image/png", makeImage("png")), studentAuthorization()))
                .andExpect(status().isForbidden());
    }

    @Test
    void absentImageReturnsNotFound() throws Exception {
        mockMvc.perform(get("/api/books/4/image").header(HttpHeaders.AUTHORIZATION, adminAuthorization()))
                .andExpect(status().isNotFound());
    }

    @Test
    void adminCanRemoveAnImageAndStudentsCannot() throws Exception {
        mockMvc.perform(upload(1, new MockMultipartFile("file", "cover.png", "image/png", makeImage("png")), adminAuthorization()))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/books/1/image").header(HttpHeaders.AUTHORIZATION, studentAuthorization()))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/books/1/image").header(HttpHeaders.AUTHORIZATION, adminAuthorization()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/books/1/image").header(HttpHeaders.AUTHORIZATION, adminAuthorization()))
                .andExpect(status().isNotFound());
    }

    @Test
    void adminCanUpdateBookDetailsAndStudentsCannot() throws Exception {
        String update = "{\"title\":\"Kotlin avanzado\",\"author\":\"Autora de prueba\",\"category\":\"Programación\"}";
        mockMvc.perform(put("/api/books/1")
                        .header(HttpHeaders.AUTHORIZATION, adminAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(update))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Kotlin avanzado"))
                .andExpect(jsonPath("$.author").value("Autora de prueba"))
                .andExpect(jsonPath("$.category").value("Programación"));

        mockMvc.perform(put("/api/books/1")
                        .header(HttpHeaders.AUTHORIZATION, studentAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(update))
                .andExpect(status().isForbidden());
    }

    @Test
    void rejectsUnsupportedMimeAndNonImageContent() throws Exception {
        mockMvc.perform(upload(1, new MockMultipartFile("file", "cover.txt", "text/plain", "not an image".getBytes(StandardCharsets.UTF_8)), adminAuthorization()))
                .andExpect(status().isUnsupportedMediaType());
        mockMvc.perform(upload(1, new MockMultipartFile("file", "cover.png", "image/png", "not an image".getBytes(StandardCharsets.UTF_8)), adminAuthorization()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsImagesLargerThanTwoMegabytes() throws Exception {
        byte[] tooLarge = new byte[2 * 1024 * 1024 + 1];
        mockMvc.perform(upload(1, new MockMultipartFile("file", "large.png", "image/png", tooLarge), adminAuthorization()))
                .andExpect(status().isPayloadTooLarge());
    }

    private MockMultipartHttpServletRequestBuilder upload(long id, MockMultipartFile file, String authorization) {
        return multipart("/api/books/{id}/image", id).file(file)
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .with(request -> {
                    request.setMethod("PUT");
                    return request;
                });
    }

    private byte[] makeImage(String format) throws Exception {
        BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, 0x336699);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, format, output);
        return output.toByteArray();
    }

    private String studentAuthorization() {
        return basic(environment.getRequiredProperty("libronfc.bootstrap.student.username"),
                environment.getRequiredProperty("libronfc.bootstrap.student.password"));
    }

    private String adminAuthorization() {
        return basic(environment.getRequiredProperty("libronfc.bootstrap.admin.username"),
                environment.getRequiredProperty("libronfc.bootstrap.admin.password"));
    }

    private String basic(String username, String password) {
        return "Basic " + Base64.getEncoder().encodeToString((username + ":" + password).getBytes(StandardCharsets.UTF_8));
    }
}
