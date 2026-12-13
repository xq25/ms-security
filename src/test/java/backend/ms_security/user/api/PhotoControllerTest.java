package backend.ms_security.user.api;

import backend.ms_security.support.TestCurrentActor;
import backend.ms_security.user.application.port.out.ProfileRepository;
import backend.ms_security.user.application.PhotoService;
import backend.ms_security.user.application.port.out.PhotoStorage;
import backend.ms_security.user.application.port.out.PhotoUpload;
import backend.ms_security.shared.api.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
                TestCurrentActor.admin().policy())))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    @DisplayName("POST /upload con una imagen → 200 {url}; el almacenamiento recibe tipo, contenido y dueño (ADR-021)")
    void subir() throws Exception {
        when(storage.store(any(), any())).thenReturn("http://localhost:8080/photos/a.png");
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", new byte[]{1, 2, 3});
        mockMvc.perform(multipart("/api/photos/upload").file(file))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("http://localhost:8080/photos/a.png"));

        ArgumentCaptor<PhotoUpload> captor = ArgumentCaptor.forClass(PhotoUpload.class);
        verify(storage).store(captor.capture(), eq(TestCurrentActor.ADMIN_ID));
        PhotoUpload stored = captor.getValue();
        assertEquals("a.png", stored.originalFilename());
        assertEquals("image/png", stored.contentType());
        assertEquals(3, stored.size());
        try (var in = stored.content().open()) {
            assertArrayEquals(new byte[]{1, 2, 3}, in.readAllBytes());
        }
    }

    @Test
    @DisplayName("B-5 corregido: subir un archivo que no es imagen → 400 con ApiResponse (antes 500)")
    void subirNoImagen() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "a.txt", "text/plain", new byte[]{1});
        mockMvc.perform(multipart("/api/photos/upload").file(file))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Solo se permiten archivos de imagen"));
        verifyNoInteractions(storage);
    }

    @Test
    @DisplayName("B-5 corregido: subir un archivo vacío → 400 con ApiResponse (antes 500)")
    void subirVacio() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", new byte[0]);
        mockMvc.perform(multipart("/api/photos/upload").file(file))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("El archivo no puede estar vacio"));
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
