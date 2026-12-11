package backend.ms_security.user.application;

import backend.ms_security.user.domain.Profile;
import backend.ms_security.user.domain.User;
import backend.ms_security.user.application.port.out.ProfileRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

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
    @DisplayName("BUG CONOCIDO P-3: findById y findProfileByUser devuelven el perfil de cualquier usuario")
    void consultasSinDueno() {
        when(profileRepository.findById("pr-1")).thenReturn(Optional.of(profile()));
        when(profileRepository.findByUserId("u-1")).thenReturn(Optional.ofNullable(profile()));

        assertDoesNotThrow(() -> profileService.findById("pr-1"));
        assertEquals("u-1", profileService.findProfileByUser("u-1").getUser().getId());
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
    @DisplayName("BUG CONOCIDO P-3: create guarda el perfil con el usuario que venga en el cuerpo")
    void createConUsuarioArbitrario() {
        Profile body = profile();
        when(profileRepository.save(body)).thenReturn(body);

        Profile response = profileService.create(body);

        assertEquals("u-1", response.getUser().getId());
    }

    @Test
    @DisplayName("update solo cambia teléfono y foto; ignora el usuario del cuerpo")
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
    }

    @Test
    @DisplayName("BUG CONOCIDO P-3: delete borra el perfil de cualquier usuario")
    void delete() {
        Profile actual = profile();
        when(profileRepository.findById("pr-1")).thenReturn(Optional.of(actual));

        assertDoesNotThrow(() -> profileService.delete("pr-1"));
        verify(profileRepository).delete(actual);
        verify(profileRepository, never()).save(any());
    }
}
