package backend.ms_security.user.application;

import backend.ms_security.access.application.OwnershipPolicy;
import backend.ms_security.support.TestCurrentActor;
import backend.ms_security.user.application.port.out.PhotoStorage;
import backend.ms_security.user.application.port.out.PhotoUpload;
import backend.ms_security.user.application.port.out.ProfileRepository;
import backend.ms_security.user.domain.Profile;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.util.Optional;

import static backend.ms_security.support.DomainAssertions.assertNotFound;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Caracterización de PhotoService (ADR-005).
 */
@ExtendWith(MockitoExtension.class)
class PhotoServiceTest {

    private static final String MY_PHOTO = "http://localhost:8080/photos/mia.png";

    @Mock private PhotoStorage storage;
    @Mock private ProfileRepository profileRepository;
    // Administrador por defecto: las pruebas que no tratan de pertenencia conservan su comportamiento (ADR-008).
    private final TestCurrentActor actor = TestCurrentActor.admin();
    @Spy  private OwnershipPolicy ownership = actor.policy();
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
    @DisplayName("un administrador borra cualquier foto")
    void administradorBorraCualquierFoto() {
        photoService.deletePhoto("http://localhost:8080/photos/foto-de-otro.png");

        verify(storage).delete("http://localhost:8080/photos/foto-de-otro.png");
    }

    @Test
    @DisplayName("el dueño borra la foto de su perfil")
    void duenoBorraSuFoto() {
        when(profileRepository.findByUserId("u-1")).thenReturn(Optional.of(new Profile("pr-1", null, MY_PHOTO)));
        actor.as("u-1", "Patient");

        photoService.deletePhoto(MY_PHOTO);

        verify(storage).delete(MY_PHOTO);
    }

    @Test
    @DisplayName("P-6 corregido: una foto que no es la de su perfil responde 404 y no se borra")
    void fotoAjena() {
        when(profileRepository.findByUserId("u-1")).thenReturn(Optional.of(new Profile("pr-1", null, MY_PHOTO)));
        actor.as("u-1", "Patient");

        assertNotFound("Foto no encontrada", () -> photoService.deletePhoto("http://localhost:8080/photos/foto-de-otro.png"));
        verifyNoInteractions(storage);
    }

    @Test
    @DisplayName("P-6 corregido: sin perfil no hay foto propia que borrar (404)")
    void sinPerfil() {
        when(profileRepository.findByUserId("u-1")).thenReturn(Optional.empty());
        actor.as("u-1", "Doctor");

        assertNotFound("Foto no encontrada", () -> photoService.deletePhoto(MY_PHOTO));
        verifyNoInteractions(storage);
    }

    @Test
    @DisplayName("una URL nula o vacía no hace nada")
    void urlVacia() {
        photoService.deletePhoto(null);
        photoService.deletePhoto("");

        verifyNoInteractions(storage);
    }
}
