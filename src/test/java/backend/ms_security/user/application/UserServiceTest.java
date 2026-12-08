package backend.ms_security.user.application;

import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.access.infrastructure.persistence.UserRoleRepository;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.auth.infrastructure.crypto.EncryptionService;
import backend.ms_security.auth.infrastructure.persistence.SessionRepository;
import backend.ms_security.integration.infrastructure.http.ClasificatorService;
import backend.ms_security.shared.api.ApiResponse;
import backend.ms_security.user.domain.Profile;
import backend.ms_security.user.domain.User;
import backend.ms_security.user.infrastructure.persistence.ProfileRepository;
import backend.ms_security.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Caracterización de UserService (ADR-005). Usa el EncryptionService real.
 */
@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final String USER_ID = "665f1c2a9b1e8a3d4c5b6a71";

    @Mock private UserRepository userRepository;
    @Mock private ProfileRepository profileRepository;
    @Mock private SessionRepository sessionRepository;
    @Mock private UserRoleRepository userRoleRepository;
    @Spy  private EncryptionService encryptionService = new EncryptionService();
    @Mock private ClasificatorService clasificatorService;

    @InjectMocks private UserService userService;

    private User stored;

    @BeforeEach
    void setUp() {
        stored = new User(USER_ID, "Ana", "ana@test.local", encryptionService.convertSHA256("Clave123"));
    }

    @Nested
    @DisplayName("consultas")
    class Consultas {

        @Test
        @DisplayName("find devuelve todos los usuarios")
        void find() {
            when(userRepository.findAll()).thenReturn(List.of(stored));

            ApiResponse<List<User>> response = userService.find();

            assertEquals(List.of(stored), response.getData());
            assertEquals("Usuarios obtenidos correctamente", response.getMessage());
        }

        @Test
        @DisplayName("BUG CONOCIDO P-1/P-2: findById devuelve cualquier usuario, con su hash de contraseña")
        void findByIdDevuelveCualquierUsuario() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));

            ApiResponse<User> response = userService.findById(USER_ID);

            assertTrue(response.isSuccess());
            assertEquals("Usuario encontrado", response.getMessage());
            assertEquals(stored.getPassword(), response.getData().getPassword());
        }

        @Test
        @DisplayName("findById de un id inexistente: \"Usuario no encontrado\"")
        void findByIdInexistente() {
            when(userRepository.findById("x")).thenReturn(Optional.empty());

            ApiResponse<User> response = userService.findById("x");

            assertFalse(response.isSuccess());
            assertEquals("Usuario no encontrado", response.getMessage());
        }

        @Test
        @DisplayName("findByEmail encuentra o responde \"Usuario no encontrado\"")
        void findByEmail() {
            when(userRepository.getUserByEmail("ana@test.local")).thenReturn(stored);
            when(userRepository.getUserByEmail("otro@test.local")).thenReturn(null);

            assertSame(stored, userService.findByEmail("ana@test.local").getData());
            assertEquals("Usuario no encontrado", userService.findByEmail("otro@test.local").getMessage());
        }

        @Test
        @DisplayName("existUserById dice si el id existe")
        void existUserById() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));
            when(userRepository.findById("x")).thenReturn(Optional.empty());

            assertTrue(userService.existUserById(USER_ID));
            assertFalse(userService.existUserById("x"));
        }
    }

    @Nested
    @DisplayName("create")
    class Create {

        @Test
        @DisplayName("BUG CONOCIDO S-6: guarda la contraseña como SHA-256 sin sal")
        void hasheaConSha256() {
            when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

            User result = userService.create(new User(null, "Ana", "ana@test.local", "123456")).getData();

            assertEquals("8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92", result.getPassword());
        }
    }

    @Nested
    @DisplayName("update")
    class Update {

        @Test
        @DisplayName("actualiza nombre y correo")
        void actualizaNombreYCorreo() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));

            ApiResponse<User> response = userService.update(USER_ID, new User(null, "Ana María", "nueva@test.local", "Clave123"));

            assertTrue(response.isSuccess());
            assertEquals("Ana María", response.getData().getName());
            assertEquals("nueva@test.local", response.getData().getEmail());
            verify(userRepository).save(stored);
        }

        @Test
        @DisplayName("BUG CONOCIDO P-4: si recibe el hash actual (como hace el perfil del front) guarda el hash del hash")
        void reenviarElHashCambiaLaContrasena() {
            String hashActual = stored.getPassword();
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));

            User result = userService.update(USER_ID, new User(null, "Ana", "ana@test.local", hashActual)).getData();

            assertNotEquals(hashActual, result.getPassword());
            assertEquals(encryptionService.convertSHA256(hashActual), result.getPassword());
        }

        @Test
        @DisplayName("BUG CONOCIDO P-4: con password null lanza NullPointerException y no guarda")
        void passwordNull() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));

            assertThrows(NullPointerException.class,
                    () -> userService.update(USER_ID, new User(null, "Ana", "ana@test.local", null)));
            verify(userRepository, never()).save(any());
        }

        @Test
        @DisplayName("BUG CONOCIDO P-1: actualiza cualquier id: el servicio no sabe quién pide el cambio")
        void actualizaCualquierUsuario() {
            User otro = new User("otro-id", "Luis", "luis@test.local", "hash");
            when(userRepository.findById("otro-id")).thenReturn(Optional.of(otro));

            assertTrue(userService.update("otro-id", new User(null, "Hackeado", "atacante@test.local", "nueva")).isSuccess());
            assertEquals("atacante@test.local", otro.getEmail());
        }

        @Test
        @DisplayName("id inexistente: \"Usuario no encontrado\"")
        void inexistente() {
            when(userRepository.findById("x")).thenReturn(Optional.empty());

            assertEquals("Usuario no encontrado", userService.update("x", new User()).getMessage());
        }
    }

    @Nested
    @DisplayName("delete")
    class Delete {

        @Test
        @DisplayName("sin relación clínica borra perfil, roles y usuario")
        void borraTodo() {
            Profile profile = new Profile("pr-1", null, null);
            List<UserRole> roles = List.of(new UserRole(stored, new Role("r-1", "Patient", "")));
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));
            when(clasificatorService.existRelation(USER_ID)).thenReturn(false);
            when(profileRepository.findProfileByUserID(USER_ID)).thenReturn(profile);
            when(userRoleRepository.getRolesByUser(USER_ID)).thenReturn(roles);

            ApiResponse<Void> response = userService.delete(USER_ID);

            assertTrue(response.isSuccess());
            assertEquals("Usuario eliminado correctamente", response.getMessage());
            verify(profileRepository).delete(profile);
            verify(userRoleRepository).deleteAll(roles);
            verify(userRepository).delete(stored);
        }

        @Test
        @DisplayName("no borra las sesiones del usuario")
        void noBorraSesiones() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));
            when(clasificatorService.existRelation(USER_ID)).thenReturn(false);

            userService.delete(USER_ID);

            verifyNoInteractions(sessionRepository);
        }

        @Test
        @DisplayName("con relación clínica responde error y no borra nada")
        void conRelacion() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));
            when(clasificatorService.existRelation(USER_ID)).thenReturn(true);

            ApiResponse<Void> response = userService.delete(USER_ID);

            assertFalse(response.isSuccess());
            assertEquals("No se puede eliminar el usuario porque tiene un Doctor o Paciente asociado en el sistema", response.getMessage());
            verify(userRepository, never()).delete(any());
            verifyNoInteractions(profileRepository, userRoleRepository);
        }

        @Test
        @DisplayName("id inexistente: \"Usuario no encontrado\"")
        void inexistente() {
            when(userRepository.findById("x")).thenReturn(Optional.empty());

            assertEquals("Usuario no encontrado", userService.delete("x").getMessage());
            verifyNoInteractions(clasificatorService);
        }
    }

    @Nested
    @DisplayName("perfil y sesión del usuario")
    class Relaciones {

        @Test
        @DisplayName("addProfile liga el perfil al usuario")
        void addProfile() {
            Profile profile = new Profile("pr-1", null, null);
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));
            when(profileRepository.findById("pr-1")).thenReturn(Optional.of(profile));

            assertEquals("Perfil asociado correctamente", userService.addProfile(USER_ID, "pr-1").getMessage());
            assertSame(stored, profile.getUser());
            verify(profileRepository).save(profile);
        }

        @Test
        @DisplayName("removeProfile desliga el perfil")
        void removeProfile() {
            Profile profile = new Profile("pr-1", null, null);
            profile.setUser(stored);
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));
            when(profileRepository.findById("pr-1")).thenReturn(Optional.of(profile));

            assertEquals("Perfil desvinculado correctamente", userService.removeProfile(USER_ID, "pr-1").getMessage());
            assertNull(profile.getUser());
        }

        @Test
        @DisplayName("addSession / removeSession ligan y desligan la sesión")
        void sesiones() {
            Session session = new Session();
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));
            when(sessionRepository.findById("s-1")).thenReturn(Optional.of(session));

            assertEquals("Sesión asociada correctamente", userService.addSession(USER_ID, "s-1").getMessage());
            assertSame(stored, session.getUser());
            assertEquals("Sesión desvinculada correctamente", userService.removeSession(USER_ID, "s-1").getMessage());
            assertNull(session.getUser());
        }

        @Test
        @DisplayName("si falta el usuario o el perfil/sesión responde error")
        void faltantes() {
            when(userRepository.findById("x")).thenReturn(Optional.empty());
            when(profileRepository.findById("pr-1")).thenReturn(Optional.empty());
            when(sessionRepository.findById("s-1")).thenReturn(Optional.empty());

            assertEquals("Usuario o perfil no encontrado", userService.addProfile("x", "pr-1").getMessage());
            assertEquals("Usuario o perfil no encontrado", userService.removeProfile("x", "pr-1").getMessage());
            assertEquals("Usuario o sesión no encontrado", userService.addSession("x", "s-1").getMessage());
            assertEquals("Usuario o sesión no encontrado", userService.removeSession("x", "s-1").getMessage());
        }
    }
}
