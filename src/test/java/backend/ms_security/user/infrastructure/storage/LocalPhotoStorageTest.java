package backend.ms_security.user.infrastructure.storage;

import backend.ms_security.user.application.port.out.PhotoUpload;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Caracterización de LocalPhotoStorage (ADR-005), sobre una carpeta temporal.
 */
class LocalPhotoStorageTest {

    @TempDir Path tempDir;

    private Path storage;
    private LocalPhotoStorage service;

    @BeforeEach
    void setUp() {
        storage = tempDir.resolve("photos");
        service = new LocalPhotoStorage(storage.toString(), "http://localhost:8080");
    }

    @Test
    @DisplayName("store crea la carpeta, guarda {uuid}_{nombre} y devuelve {baseUrl}/photos/{archivo}")
    void store() throws Exception {
        String url = service.store(new PhotoUpload("a.png", "image/png", 3,
                () -> new ByteArrayInputStream(new byte[]{1, 2, 3})));

        assertTrue(url.startsWith("http://localhost:8080/photos/"));
        assertTrue(url.endsWith("_a.png"));
        String filename = url.substring(url.lastIndexOf('/') + 1);
        assertArrayEquals(new byte[]{1, 2, 3}, Files.readAllBytes(storage.resolve(filename)));
    }

    @Test
    @DisplayName("BUG CONOCIDO P-6: delete borra el archivo que nombre la URL, venga de donde venga")
    void deletePorNombre() throws Exception {
        Files.createDirectories(storage);
        Path otherUsersPhoto = Files.writeString(storage.resolve("foto-de-otro.png"), "x");

        service.delete("http://cualquier-host/lo-que-sea/foto-de-otro.png");

        assertFalse(Files.exists(otherUsersPhoto));
    }

    @Test
    @DisplayName("delete de un archivo que no existe no falla")
    void deleteInexistente() {
        assertDoesNotThrow(() -> service.delete("http://localhost:8080/photos/no-existe.png"));
    }
}
