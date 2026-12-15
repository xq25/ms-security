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
import java.util.List;
import java.util.Optional;

import static backend.ms_security.support.DomainAssertions.assertInvalidRequest;
import static backend.ms_security.support.DomainAssertions.assertNotFound;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * PhotoService: subida con dueño, borrado de fotos propias y limpieza del perfil (ADR-008, ADR-021).
 */
@ExtendWith(MockitoExtension.class)
class PhotoServiceTest {

    private static final String MY_PHOTO = "http://localhost:8080/photos/mia.png";
    private static final String UPLOADED = "http://localhost:8080/photos/u-1_subida.png";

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
    @DisplayName("ADR-021: sube una imagen a nombre de quien la sube y devuelve la URL del almacenamiento")
    void subeImagen() {
        PhotoUpload file = photo("a.png", "image/png", new byte[]{1, 2, 3});
        actor.as("u-1", "Patient");
        when(storage.store(file, "u-1")).thenReturn(UPLOADED);

        assertEquals(UPLOADED, photoService.uploadPhoto(file));
    }

    @Test
    @DisplayName("B-5 corregido: archivo vacío → 400 (antes RuntimeException, 500)")
    void vacio() {
        assertInvalidRequest("El archivo no puede estar vacio",
                () -> photoService.uploadPhoto(photo("a.png", "image/png", new byte[0])));
        verifyNoInteractions(storage);
    }

    @Test
    @DisplayName("B-5 corregido: lo que no es image/* → 400")
    void noImagen() {
        assertInvalidRequest("Solo se permiten archivos de imagen",
                () -> photoService.uploadPhoto(photo("a.pdf", "application/pdf", new byte[]{1})));
        verifyNoInteractions(storage);
    }

    @Test
    @DisplayName("ADR-021: una imagen fuera de PNG, JPG, GIF o WEBP (por ejemplo SVG, que puede llevar scripts) → 400")
    void formatoNoPermitido() {
        assertInvalidRequest("Solo se permiten imágenes PNG, JPG, GIF o WEBP",
                () -> photoService.uploadPhoto(photo("a.svg", "image/svg+xml", new byte[]{1})));
        verifyNoInteractions(storage);
    }

    @Test
    @DisplayName("un administrador borra cualquier foto")
    void administradorBorraCualquierFoto() {
        photoService.deletePhoto("http://localhost:8080/photos/foto-de-otro.png");

        verify(storage).delete("http://localhost:8080/photos/foto-de-otro.png");
    }

    @Test
    @DisplayName("el dueño borra la foto de su perfil (fotos anteriores a ADR-021, sin dueño en el nombre)")
    void duenoBorraSuFoto() {
        when(profileRepository.findByUserId("u-1")).thenReturn(Optional.of(new Profile("pr-1", null, MY_PHOTO)));
        actor.as("u-1", "Patient");

        photoService.deletePhoto(MY_PHOTO);

        verify(storage).delete(MY_PHOTO);
    }

    @Test
    @DisplayName("B-10 corregido: el dueño borra una foto que subió y no quedó en su perfil")
    void duenoBorraFotoSuelta() {
        when(storage.ownerOf(UPLOADED)).thenReturn(Optional.of("u-1"));
        actor.as("u-1", "Patient");

        photoService.deletePhoto(UPLOADED);

        verify(storage).delete(UPLOADED);
        verify(profileRepository, never()).findByUserId(any());
    }

    @Test
    @DisplayName("B-9 corregido: borrar la foto deja sin foto a los perfiles que la usaban")
    void borrarLimpiaElPerfil() {
        Profile perfil = new Profile("pr-1", "300", MY_PHOTO);
        when(profileRepository.findByUserId("u-1")).thenReturn(Optional.of(perfil));
        when(profileRepository.findByPhoto(MY_PHOTO)).thenReturn(List.of(perfil));
        actor.as("u-1", "Patient");

        photoService.deletePhoto(MY_PHOTO);

        assertNull(perfil.getPhoto());
        assertEquals("300", perfil.getPhone());
        verify(profileRepository).save(perfil);
    }

    @Test
    @DisplayName("P-6 corregido: una foto subida por otro, que no está en su perfil, responde 404 y no se borra")
    void fotoAjena() {
        String deOtro = "http://localhost:8080/photos/u-2_otra.png";
        when(storage.ownerOf(deOtro)).thenReturn(Optional.of("u-2"));
        when(profileRepository.findByUserId("u-1")).thenReturn(Optional.of(new Profile("pr-1", null, MY_PHOTO)));
        actor.as("u-1", "Patient");

        assertNotFound("Foto no encontrada", () -> photoService.deletePhoto(deOtro));
        verify(storage, never()).delete(any());
        verify(profileRepository, never()).save(any());
    }

    @Test
    @DisplayName("P-6 corregido: sin perfil ni foto subida por él, no hay foto propia que borrar (404)")
    void sinPerfil() {
        when(profileRepository.findByUserId("u-1")).thenReturn(Optional.empty());
        actor.as("u-1", "Doctor");

        assertNotFound("Foto no encontrada", () -> photoService.deletePhoto(MY_PHOTO));
        verify(storage, never()).delete(any());
    }

    @Test
    @DisplayName("una URL nula o vacía no hace nada")
    void urlVacia() {
        photoService.deletePhoto(null);
        photoService.deletePhoto("");

        verifyNoInteractions(storage);
    }

    @Test
    @DisplayName("discardReplaced borra la foto que el perfil dejó: anterior a ADR-021 o del mismo dueño")
    void descartaReemplazada() {
        when(storage.isStored(MY_PHOTO)).thenReturn(true);
        when(storage.ownerOf(MY_PHOTO)).thenReturn(Optional.empty());

        photoService.discardReplaced(MY_PHOTO, "u-1");

        verify(storage).delete(MY_PHOTO);
    }

    @Test
    @DisplayName("discardReplaced no borra una URL externa ni la foto de otro usuario")
    void noDescartaAjenaNiExterna() {
        String externa = "https://cdn.example.com/a.png";
        String deOtro = "http://localhost:8080/photos/u-2_otra.png";
        when(storage.isStored(externa)).thenReturn(false);
        when(storage.isStored(deOtro)).thenReturn(true);
        when(storage.ownerOf(deOtro)).thenReturn(Optional.of("u-2"));

        photoService.discardReplaced(externa, "u-1");
        photoService.discardReplaced(deOtro, "u-1");

        verify(storage, never()).delete(any());
    }

    @Test
    @DisplayName("B-11: discardAllOf borra las fotos que subió el usuario y la de su perfil si es anterior a ADR-021")
    void descartaTodasLasDelUsuario() {
        when(storage.isStored(MY_PHOTO)).thenReturn(true);
        when(storage.ownerOf(MY_PHOTO)).thenReturn(Optional.empty());

        photoService.discardAllOf("u-1", MY_PHOTO);

        verify(storage).deleteOwnedBy("u-1");
        verify(storage).delete(MY_PHOTO);
    }

    @Test
    @DisplayName("B-11: si borrar las fotos del usuario falla no lanza error (el usuario ya se borró)")
    void descarteDelUsuarioFallido() {
        when(storage.deleteOwnedBy("u-1")).thenThrow(new RuntimeException("disco"));

        assertDoesNotThrow(() -> photoService.discardAllOf("u-1", null));
        verify(storage, never()).delete(any());
    }

    @Test
    @DisplayName("discardReplaced: si el borrado falla no lanza error (el perfil ya se guardó)")
    void descarteFallido() {
        when(storage.isStored(MY_PHOTO)).thenReturn(true);
        when(storage.ownerOf(MY_PHOTO)).thenReturn(Optional.empty());
        doThrow(new RuntimeException("disco")).when(storage).delete(MY_PHOTO);

        assertDoesNotThrow(() -> photoService.discardReplaced(MY_PHOTO, "u-1"));
    }
}
