package backend.ms_security.user.application;

import backend.ms_security.user.application.port.out.PhotoStorage;
import backend.ms_security.user.application.port.out.PhotoUpload;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Caracterización de PhotoService (ADR-005).
 */
@ExtendWith(MockitoExtension.class)
class PhotoServiceTest {

    @Mock private PhotoStorage storage;
    @InjectMocks private PhotoService photoService;

    private static PhotoUpload photo(String name, String contentType, byte[] content) {
        return new PhotoUpload(name, contentType, content.length, () -> new ByteArrayInputStream(content));
    }

    @Test
    @DisplayName("sube una imagen y devuelve la URL del almacenamiento")
    void subeImagen() {
        PhotoUpload file = photo("a.png", "image/png", new byte[]{1, 2, 3});
        when(storage.store(file)).thenReturn("http://localhost:8080/photos/x_a.png");

        assertEquals("http://localhost:8080/photos/x_a.png", photoService.uploadPhoto(file));
    }

    @Test
    @DisplayName("rechaza archivo vacío con RuntimeException")
    void vacio() {
        PhotoUpload file = photo("a.png", "image/png", new byte[0]);

        RuntimeException ex = assertThrows(RuntimeException.class, () -> photoService.uploadPhoto(file));
        assertEquals("El archivo no puede estar vacio", ex.getMessage());
        verifyNoInteractions(storage);
    }

    @Test
    @DisplayName("rechaza lo que no sea image/* con RuntimeException")
    void noImagen() {
        PhotoUpload file = photo("a.pdf", "application/pdf", new byte[]{1});

        RuntimeException ex = assertThrows(RuntimeException.class, () -> photoService.uploadPhoto(file));
        assertEquals("Solo se permiten archivos de imagen", ex.getMessage());
        verifyNoInteractions(storage);
    }

    @Test
    @DisplayName("BUG CONOCIDO P-6: borra la foto de cualquier URL, sin comprobar de quién es")
    void borraCualquierFoto() {
        photoService.deletePhoto("http://localhost:8080/photos/foto-de-otro.png");

        verify(storage).delete("http://localhost:8080/photos/foto-de-otro.png");
    }

    @Test
    @DisplayName("una URL nula o vacía no hace nada")
    void urlVacia() {
        photoService.deletePhoto(null);
        photoService.deletePhoto("");

        verifyNoInteractions(storage);
    }
}
