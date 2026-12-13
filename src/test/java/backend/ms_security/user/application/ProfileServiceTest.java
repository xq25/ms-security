package backend.ms_security.user.application;

import backend.ms_security.access.application.OwnershipPolicy;
import backend.ms_security.support.TestCurrentActor;
import backend.ms_security.user.application.port.out.UserRepository;
import backend.ms_security.user.domain.Profile;
import backend.ms_security.user.domain.User;
import backend.ms_security.user.application.port.out.ProfileRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static backend.ms_security.support.DomainAssertions.assertConflict;
import static backend.ms_security.support.DomainAssertions.assertInvalidRequest;
import static backend.ms_security.support.DomainAssertions.assertNotFound;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Caracterización de ProfileService (ADR-005).
 */
@ExtendWith(MockitoExtension.class)
class ProfileServiceTest {

    @Mock private ProfileRepository profileRepository;
    @Mock private UserRepository userRepository;
    @Mock private PhotoService photoService;
    // Administrador por defecto: las pruebas que no tratan de pertenencia conservan su comportamiento (ADR-008).
    private final TestCurrentActor actor = TestCurrentActor.admin();
    @Spy  private OwnershipPolicy ownership = actor.policy();
    @InjectMocks private ProfileService profileService;

    private Profile profile() {
        Profile profile = new Profile("pr-1", "3001234567", "http://x/photos/a.png");
        profile.setUser(new User("u-1", "Ana", "ana@test.local", "hash"));
        return profile;
    }

    @Test
    @DisplayName("createEmptyFor guarda un perfil vacío ligado al usuario (registro y primer login OAuth)")
    void createEmptyFor() {
        User user = new User("u-1", "Ana", "ana@test.local", "hash");
        when(profileRepository.save(any(Profile.class))).thenAnswer(inv -> inv.getArgument(0));

        Profile created = profileService.createEmptyFor(user);

        assertSame(user, created.getUser());
        assertNull(created.getId());
        assertNull(created.getPhone());
        assertNull(created.getPhoto());
        verify(profileRepository).save(created);
    }

    @Test
    @DisplayName("find devuelve todos los perfiles")
    void find() {
        when(profileRepository.findAll()).thenReturn(List.of(profile()));

        List<Profile> response = profileService.find();

        assertEquals(1, response.size());
    }

    @Test
    @DisplayName("P-3 corregido: el dueño lee su perfil; uno ajeno responde igual que uno inexistente (404)")
    void consultasConDueno() {
        when(profileRepository.findById("pr-1")).thenReturn(Optional.of(profile()));
        when(profileRepository.findByUserId("u-1")).thenReturn(Optional.ofNullable(profile()));

        actor.as("u-1", "Patient");
        assertDoesNotThrow(() -> profileService.findById("pr-1"));
        assertEquals("u-1", profileService.findProfileByUser("u-1").getUser().getId());

        actor.as("otro", "Patient", "Doctor");
        assertNotFound("Perfil no encontrado", () -> profileService.findById("pr-1"));
        assertNotFound("Perfil no encontrado para ese usuario", () -> profileService.findProfileByUser("u-1"));
        assertNotFound("Perfil no encontrado", () -> profileService.update("pr-1", new Profile()));
        assertNotFound("Perfil no encontrado", () -> profileService.delete("pr-1"));
        verify(profileRepository, never()).save(any());
        verify(profileRepository, never()).delete(any());
    }

    @Test
    @DisplayName("el listado es solo para administradores; Security Admin también lo es")
    void listado() {
        actor.as("u-1", "Patient");
        assertNotFound("Perfil no encontrado", () -> profileService.find());

        actor.as("u-1", "Security Admin");
        when(profileRepository.findAll()).thenReturn(List.of(profile()));
        assertEquals(1, profileService.find().size());
    }

    @Test
    @DisplayName("un perfil sin usuario (DBRef roto) solo lo ve un administrador")
    void perfilSinUsuario() {
        when(profileRepository.findById("pr-x")).thenReturn(Optional.of(new Profile("pr-x", null, null)));

        assertDoesNotThrow(() -> profileService.findById("pr-x"));
        actor.as("u-1", "Patient");
        assertNotFound("Perfil no encontrado", () -> profileService.findById("pr-x"));
    }

    @Test
    @DisplayName("no encontrado: mensajes de error")
    void noEncontrado() {
        when(profileRepository.findById("x")).thenReturn(Optional.empty());
        when(profileRepository.findByUserId("x")).thenReturn(Optional.ofNullable(null));

        assertNotFound("Perfil no encontrado", () -> profileService.findById("x"));
        assertNotFound("Perfil no encontrado para ese usuario", () -> profileService.findProfileByUser("x"));
        assertNotFound("Perfil no encontrado", () -> profileService.update("x", new Profile()));
        assertNotFound("Perfil no encontrado", () -> profileService.delete("x"));
    }

    @Test
    @DisplayName("un administrador crea el perfil con el usuario del cuerpo, que debe existir (ADR-020)")
    void createAdministrador() {
        Profile body = profile();
        User ana = new User("u-1", "Ana", "ana@test.local", "hash");
        when(userRepository.findById("u-1")).thenReturn(Optional.of(ana));
        when(profileRepository.save(body)).thenReturn(body);

        Profile response = profileService.create(body);

        assertSame(ana, response.getUser());
    }

    @Test
    @DisplayName("ADR-020: un administrador sin usuario en el cuerpo recibe 400; con un usuario inexistente, 404; no guarda")
    void createAdministradorSinUsuario() {
        Profile sinUsuario = new Profile(null, "300", null);
        assertInvalidRequest("El usuario del perfil es obligatorio", () -> profileService.create(sinUsuario));

        Profile otro = profile();
        when(userRepository.findById("u-1")).thenReturn(Optional.empty());
        assertNotFound("Usuario no encontrado", () -> profileService.create(otro));

        verify(profileRepository, never()).save(any());
    }

    @Test
    @DisplayName("B-8 corregido: un administrador no puede crear un segundo perfil para un usuario: 409")
    void createAdministradorSegundoPerfil() {
        Profile body = profile();
        User ana = new User("u-1", "Ana", "ana@test.local", "hash");
        when(userRepository.findById("u-1")).thenReturn(Optional.of(ana));
        when(profileRepository.findByUserId("u-1")).thenReturn(Optional.of(new Profile("pr-0", null, null)));

        assertConflict("El usuario ya tiene un perfil", () -> profileService.create(body));
        verify(profileRepository, never()).save(any());
    }

    @Test
    @DisplayName("P-3 corregido: cualquier otro crea solo su perfil; el usuario sale del token, no del cuerpo")
    void createPropio() {
        Profile body = profile();   // trae al usuario u-1 en el cuerpo
        User yo = new User("yo", "Yo", "yo@test.local", "hash");
        when(userRepository.findById("yo")).thenReturn(Optional.of(yo));
        when(profileRepository.save(body)).thenReturn(body);
        actor.as("yo", "Patient");

        Profile response = profileService.create(body);

        assertSame(yo, response.getUser());
    }

    @Test
    @DisplayName("B-8 corregido: si el usuario ya tiene perfil responde 409 y no guarda (antes creaba un segundo y el GET respondía 500)")
    void createSegundoPerfil() {
        Profile body = profile();
        User yo = new User("yo", "Yo", "yo@test.local", "hash");
        when(userRepository.findById("yo")).thenReturn(Optional.of(yo));
        when(profileRepository.findByUserId("yo")).thenReturn(Optional.of(new Profile("pr-yo", null, null)));
        actor.as("yo", "Patient");

        assertConflict("El usuario ya tiene un perfil", () -> profileService.create(body));
        verify(profileRepository, never()).save(any());
    }

    @Test
    @DisplayName("update solo cambia teléfono y foto; ignora el usuario del cuerpo; descarta la foto anterior (ADR-021)")
    void updateTelefonoYFoto() {
        Profile actual = profile();
        when(profileRepository.findById("pr-1")).thenReturn(Optional.of(actual));
        Profile body = new Profile(null, "3110000000", "http://x/photos/b.png");
        body.setUser(new User("otro", "Luis", "luis@test.local", "hash"));

        Profile response = profileService.update("pr-1", body);

        assertEquals("3110000000", response.getPhone());
        assertEquals("http://x/photos/b.png", response.getPhoto());
        assertEquals("u-1", response.getUser().getId());
        verify(profileRepository).save(actual);
        verify(photoService).discardReplaced("http://x/photos/a.png", "u-1");
    }

    @Test
    @DisplayName("P-7 corregido: el dueño no puede poner en su perfil una foto que no subió: 400 y no cambia nada")
    void updateFotoAjena() {
        Profile actual = profile();
        when(profileRepository.findById("pr-1")).thenReturn(Optional.of(actual));
        when(photoService.belongsTo("http://x/photos/de-luis.png", "u-1")).thenReturn(false);
        actor.as("u-1", "Patient");

        assertInvalidRequest("La foto no pertenece a este usuario",
                () -> profileService.update("pr-1", new Profile(null, "999", "http://x/photos/de-luis.png")));
        assertEquals("3001234567", actual.getPhone());
        assertEquals("http://x/photos/a.png", actual.getPhoto());
        verify(profileRepository, never()).save(any());
        verify(photoService, never()).discardReplaced(any(), any());
    }

    @Test
    @DisplayName("ADR-021: el dueño pone una foto que subió; la anterior se descarta")
    void updateFotoPropia() {
        Profile actual = profile();
        when(profileRepository.findById("pr-1")).thenReturn(Optional.of(actual));
        when(photoService.belongsTo("http://x/photos/u-1_nueva.png", "u-1")).thenReturn(true);
        actor.as("u-1", "Patient");

        profileService.update("pr-1", new Profile(null, "300", "http://x/photos/u-1_nueva.png"));

        assertEquals("http://x/photos/u-1_nueva.png", actual.getPhoto());
        verify(photoService).discardReplaced("http://x/photos/a.png", "u-1");
    }

    @Test
    @DisplayName("ADR-021: quitar la foto (vacía) o dejar la misma no consulta el dueño; solo al quitarla se descarta la anterior")
    void updateQuitarOMismaFoto() {
        Profile actual = profile();
        when(profileRepository.findById("pr-1")).thenReturn(Optional.of(actual));
        actor.as("u-1", "Patient");

        profileService.update("pr-1", new Profile(null, "300", "http://x/photos/a.png"));
        verify(photoService, never()).discardReplaced(any(), any());

        profileService.update("pr-1", new Profile(null, "300", ""));
        assertEquals("", actual.getPhoto());
        verify(photoService).discardReplaced("http://x/photos/a.png", "u-1");
        verify(photoService, never()).belongsTo(any(), any());
    }

    @Test
    @DisplayName("delete: el dueño borra su perfil")
    void delete() {
        actor.as("u-1", "Patient");
        Profile actual = profile();
        when(profileRepository.findById("pr-1")).thenReturn(Optional.of(actual));

        assertDoesNotThrow(() -> profileService.delete("pr-1"));
        verify(profileRepository).delete(actual);
        verify(profileRepository, never()).save(any());
        verify(photoService).discardReplaced("http://x/photos/a.png", "u-1");
    }
}
