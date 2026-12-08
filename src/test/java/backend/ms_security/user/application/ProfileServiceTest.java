package backend.ms_security.user.application;

import backend.ms_security.shared.api.ApiResponse;
import backend.ms_security.user.domain.Profile;
import backend.ms_security.user.domain.User;
import backend.ms_security.user.infrastructure.persistence.ProfileRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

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
    @DisplayName("find devuelve todos los perfiles")
    void find() {
        when(profileRepository.findAll()).thenReturn(List.of(profile()));

        ApiResponse<List<Profile>> response = profileService.find();

        assertEquals(1, response.getData().size());
        assertEquals("Perfiles obtenidos correctamente", response.getMessage());
    }

    @Test
    @DisplayName("BUG CONOCIDO P-3: findById y findProfileByUser devuelven el perfil de cualquier usuario")
    void consultasSinDueno() {
        when(profileRepository.findById("pr-1")).thenReturn(Optional.of(profile()));
        when(profileRepository.findProfileByUserID("u-1")).thenReturn(profile());

        assertEquals("Perfil encontrado", profileService.findById("pr-1").getMessage());
        assertEquals("u-1", profileService.findProfileByUser("u-1").getData().getUser().getId());
    }

    @Test
    @DisplayName("no encontrado: mensajes de error")
    void noEncontrado() {
        when(profileRepository.findById("x")).thenReturn(Optional.empty());
        when(profileRepository.findProfileByUserID("x")).thenReturn(null);

        assertEquals("Perfil no encontrado", profileService.findById("x").getMessage());
        assertEquals("Perfil no encontrado para ese usuario", profileService.findProfileByUser("x").getMessage());
        assertEquals("Perfil no encontrado", profileService.update("x", new Profile()).getMessage());
        assertEquals("Perfil no encontrado", profileService.delete("x").getMessage());
    }

    @Test
    @DisplayName("BUG CONOCIDO P-3: create guarda el perfil con el usuario que venga en el cuerpo")
    void createConUsuarioArbitrario() {
        Profile body = profile();
        when(profileRepository.save(body)).thenReturn(body);

        ApiResponse<Profile> response = profileService.create(body);

        assertEquals("u-1", response.getData().getUser().getId());
        assertEquals("Perfil creado correctamente", response.getMessage());
    }

    @Test
    @DisplayName("update solo cambia teléfono y foto; ignora el usuario del cuerpo")
    void updateTelefonoYFoto() {
        Profile actual = profile();
        when(profileRepository.findById("pr-1")).thenReturn(Optional.of(actual));
        Profile body = new Profile(null, "3110000000", "http://x/photos/b.png");
        body.setUser(new User("otro", "Luis", "luis@test.local", "hash"));

        ApiResponse<Profile> response = profileService.update("pr-1", body);

        assertEquals("3110000000", response.getData().getPhone());
        assertEquals("http://x/photos/b.png", response.getData().getPhoto());
        assertEquals("u-1", response.getData().getUser().getId());
        verify(profileRepository).save(actual);
    }

    @Test
    @DisplayName("BUG CONOCIDO P-3: delete borra el perfil de cualquier usuario")
    void delete() {
        Profile actual = profile();
        when(profileRepository.findById("pr-1")).thenReturn(Optional.of(actual));

        assertEquals("Perfil eliminado correctamente", profileService.delete("pr-1").getMessage());
        verify(profileRepository).delete(actual);
        verify(profileRepository, never()).save(any());
    }
}
