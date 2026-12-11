package backend.ms_security.user.api;

import backend.ms_security.support.TestCurrentActor;
import backend.ms_security.user.application.port.out.ProfileRepository;
import backend.ms_security.user.application.PhotoService;
import backend.ms_security.user.application.port.out.PhotoStorage;
import backend.ms_security.user.application.port.out.PhotoUpload;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Caracterización HTTP de /api/photos (fase 2, ADR-005): controlador y servicio reales, almacenamiento simulado.
 * Estas rutas no usan ApiResponse: responden {"url": ...} y {"message": ...}.
 */
class PhotoControllerTest {

    private PhotoStorage storage;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        storage = mock(PhotoStorage.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new PhotoController(new PhotoService(storage,
                mock(ProfileRepository.class),
                TestCurrentActor.admin().policy()))).build();
    }

    @Test
    @DisplayName("POST /upload con una imagen → 200 {url}; el almacenamiento recibe nombre, tipo y contenido")
    void subir() throws Exception {
        when(storage.store(any())).thenReturn("http://localhost:8080/photos/a.png");
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", new byte[]{1, 2, 3});
        mockMvc.perform(multipart("/api/photos/upload").file(file))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("http://localhost:8080/photos/a.png"));

        ArgumentCaptor<PhotoUpload> captor = ArgumentCaptor.forClass(PhotoUpload.class);
        verify(storage).store(captor.capture());
        PhotoUpload stored = captor.getValue();
        assertEquals("a.png", stored.originalFilename());
        assertEquals("image/png", stored.contentType());
        assertEquals(3, stored.size());
        try (var in = stored.content().open()) {
            assertArrayEquals(new byte[]{1, 2, 3}, in.readAllBytes());
        }
    }

    @Test
    @DisplayName("BUG CONOCIDO B-5: subir un archivo que no es imagen lanza RuntimeException (500 en la app; debería ser 400)")
    void subirNoImagen() {
        MockMultipartFile file = new MockMultipartFile("file", "a.txt", "text/plain", new byte[]{1});
        ServletException e = assertThrows(ServletException.class,
                () -> mockMvc.perform(multipart("/api/photos/upload").file(file)));
        assertEquals(RuntimeException.class, e.getCause().getClass());
        assertEquals("Solo se permiten archivos de imagen", e.getCause().getMessage());
        verifyNoInteractions(storage);
    }

    @Test
    @DisplayName("BUG CONOCIDO B-5: subir un archivo vacío lanza RuntimeException (500 en la app; debería ser 400)")
    void subirVacio() {
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", new byte[0]);
        ServletException e = assertThrows(ServletException.class,
                () -> mockMvc.perform(multipart("/api/photos/upload").file(file)));
        assertEquals("El archivo no puede estar vacio", e.getCause().getMessage());
    }

    @Test
    @DisplayName("DELETE /delete?url= → 200 {message}")
    void borrar() throws Exception {
        mockMvc.perform(delete("/api/photos/delete").param("url", "http://localhost:8080/photos/a.png"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Foto eliminada correctamente"));
        verify(storage).delete("http://localhost:8080/photos/a.png");
    }
}
