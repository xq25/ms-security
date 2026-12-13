package backend.ms_security.user.infrastructure.storage;

import backend.ms_security.user.application.port.out.PhotoUpload;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * LocalPhotoStorage sobre una carpeta temporal (ADR-005, ADR-021).
 */
class LocalPhotoStorageTest {

    private static final String OWNER = "6b1d049aca7e2f58758c4c12";

    @TempDir Path tempDir;

    private Path storage;
    private LocalPhotoStorage service;

    @BeforeEach
    void setUp() {
        storage = tempDir.resolve("photos");
        service = new LocalPhotoStorage(storage.toString(), "http://localhost:8080");
    }

    private static PhotoUpload png(String name) {
        return new PhotoUpload(name, "image/png", 3, () -> new ByteArrayInputStream(new byte[]{1, 2, 3}));
    }

    @Test
    @DisplayName("ADR-021: store crea la carpeta, guarda {dueño}_{uuid}.{ext} sin el nombre original y devuelve {baseUrl}/photos/{archivo}")
    void store() throws Exception {
        String url = service.store(png("../../mi foto.png"), OWNER);

        assertTrue(url.startsWith("http://localhost:8080/photos/" + OWNER + "_"));
        assertTrue(url.endsWith(".png"));
        assertFalse(url.contains("mi foto"));
        String filename = url.substring(url.lastIndexOf('/') + 1);
        assertArrayEquals(new byte[]{1, 2, 3}, Files.readAllBytes(storage.resolve(filename)));
        assertEquals(Optional.of(OWNER), service.ownerOf(url));
        assertTrue(service.isStored(url));
    }

    @Test
    @DisplayName("ADR-021: la extensión sale del tipo (image/jpeg → .jpg); un formato no permitido o un dueño inválido no se guarda")
    void storeExtensionYDueno() {
        String url = service.store(new PhotoUpload("a.jpeg", "image/jpeg", 1, () -> new ByteArrayInputStream(new byte[]{1})), OWNER);
        assertTrue(url.endsWith(".jpg"));

        assertThrows(IllegalArgumentException.class,
                () -> service.store(new PhotoUpload("a.svg", "image/svg+xml", 1, () -> new ByteArrayInputStream(new byte[]{1})), OWNER));
        assertThrows(IllegalArgumentException.class, () -> service.store(png("a.png"), "../otro"));
    }

    @Test
    @DisplayName("ownerOf: vacío para fotos anteriores a ADR-021, URLs externas y nombres que no siguen el formato")
    void ownerOfSinDueno() {
        assertTrue(service.ownerOf("http://localhost:8080/photos/9c770a18-6e32-4f34-98f3-1fb741ce5136_p.png").isEmpty());
        assertTrue(service.ownerOf("https://cdn.example.com/a.png").isEmpty());
        assertTrue(service.ownerOf("http://x/photos/" + OWNER + "_no-uuid.png").isEmpty());
        assertTrue(service.ownerOf(null).isEmpty());
    }

    @Test
    @DisplayName("isStored: solo archivos que existen en la carpeta, nombrados en una URL /photos/ y sin salir de ella")
    void isStored() throws Exception {
        Files.createDirectories(storage);
        Files.writeString(storage.resolve("vieja_p.png"), "x");
        Files.writeString(tempDir.resolve("fuera.png"), "x");

        assertTrue(service.isStored("http://localhost/api/security/photos/vieja_p.png"));
        assertFalse(service.isStored("http://localhost:8080/photos/no-existe.png"));
        assertFalse(service.isStored("https://cdn.example.com/vieja_p.png"));
        assertFalse(service.isStored("http://localhost:8080/photos/..\\fuera.png"));
        assertFalse(service.isStored(null));
    }

    @Test
    @DisplayName("delete borra el archivo que nombra la URL; quién puede borrar lo decide PhotoService (P-6)")
    void deletePorNombre() throws Exception {
        Files.createDirectories(storage);
        Path photo = Files.writeString(storage.resolve("foto.png"), "x");

        service.delete("http://localhost:8080/photos/foto.png");

        assertFalse(Files.exists(photo));
    }

    @Test
    @DisplayName("B-11: deleteOwnedBy borra solo las fotos con ese dueño en el nombre")
    void deleteOwnedBy() throws Exception {
        String mia1 = service.store(png("a.png"), OWNER);
        String mia2 = service.store(png("b.png"), OWNER);
        String deOtro = service.store(png("c.png"), "7c2e049aca7e2f58758c4a01");
        Files.writeString(storage.resolve(OWNER + "_sin-formato.png"), "x");
        Files.writeString(storage.resolve("vieja_p.png"), "x");

        assertEquals(2, service.deleteOwnedBy(OWNER));

        assertFalse(service.isStored(mia1));
        assertFalse(service.isStored(mia2));
        assertTrue(service.isStored(deOtro));
        assertTrue(Files.exists(storage.resolve(OWNER + "_sin-formato.png")));
        assertTrue(Files.exists(storage.resolve("vieja_p.png")));
    }

    @Test
    @DisplayName("deleteOwnedBy sin carpeta o sin dueño no falla")
    void deleteOwnedBySinCarpeta() {
        assertEquals(0, service.deleteOwnedBy(OWNER));
        assertEquals(0, service.deleteOwnedBy(null));
    }

    @Test
    @DisplayName("delete de un archivo que no existe no falla")
    void deleteInexistente() {
        assertDoesNotThrow(() -> service.delete("http://localhost:8080/photos/no-existe.png"));
    }
}
