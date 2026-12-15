package backend.ms_security.user.application;

import backend.ms_security.access.application.OwnershipPolicy;
import backend.ms_security.support.TestCurrentActor;
import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.access.application.port.out.UserRoleRepository;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.auth.infrastructure.crypto.Pbkdf2PasswordHasher;
import backend.ms_security.auth.application.UserSessions;
import backend.ms_security.auth.application.port.out.PasswordResetRepository;
import backend.ms_security.auth.application.port.out.SessionRepository;
import backend.ms_security.shared.domain.exception.ExternalServiceException;
import backend.ms_security.user.domain.Profile;
import backend.ms_security.user.domain.User;
import backend.ms_security.user.application.port.out.ClinicalRelationChecker;
import backend.ms_security.user.application.port.out.ProfileRepository;
import backend.ms_security.user.application.port.out.UserRepository;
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

import static backend.ms_security.support.DomainAssertions.assertNotFound;
import static backend.ms_security.support.DomainAssertions.assertConflict;
import static backend.ms_security.support.DomainAssertions.assertInvalidRequest;
import static backend.ms_security.support.DomainAssertions.assertUnavailable;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Caracterización de UserService (ADR-005). Usa el Pbkdf2PasswordHasher real, con pocas iteraciones.
 */
@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final String USER_ID = "665f1c2a9b1e8a3d4c5b6a71";

    @Mock private UserRepository userRepository;
    @Mock private ProfileRepository profileRepository;
    @Mock private SessionRepository sessionRepository;
    @Mock private PasswordResetRepository passwordResetRepository;
    @Mock private UserSessions userSessions;
    @Mock private UserRoleRepository userRoleRepository;
    @Spy  private Pbkdf2PasswordHasher passwordHasher = new Pbkdf2PasswordHasher(1_000);
    @Mock private ClinicalRelationChecker clinicalRelationChecker;
    @Mock private PhotoService photoService;
    // Administrador por defecto: las pruebas que no tratan de pertenencia conservan su comportamiento (ADR-008).
    private final TestCurrentActor actor = TestCurrentActor.admin();
    @Spy  private OwnershipPolicy ownership = actor.policy();

    @InjectMocks private UserService userService;

    private User stored;

    @BeforeEach
    void setUp() {
        stored = new User(USER_ID, "Ana", "ana@test.local", passwordHasher.hash("Clave123"));
    }

    @Nested
    @DisplayName("consultas")
    class Consultas {

        @Test
        @DisplayName("find devuelve todos los usuarios")
        void find() {
            when(userRepository.findAll()).thenReturn(List.of(stored));

            List<User> response = userService.find();

            assertEquals(List.of(stored), response);
        }

        @Test
        @DisplayName("findById devuelve la entidad con su hash; la API responde UserResponse, sin él (ADR-009)")
        void findByIdDevuelveCualquierUsuario() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));

            User response = userService.findById(USER_ID);

            assertEquals(stored.getPassword(), response.getPassword());
        }

        @Test
        @DisplayName("findById de un id inexistente: \"Usuario no encontrado\"")
        void findByIdInexistente() {
            when(userRepository.findById("x")).thenReturn(Optional.empty());

            assertNotFound("Usuario no encontrado", () -> userService.findById("x"));
        }

        @Test
        @DisplayName("findByEmail encuentra o responde \"Usuario no encontrado\"")
        void findByEmail() {
            when(userRepository.findByEmail("ana@test.local")).thenReturn(Optional.ofNullable(stored));
            when(userRepository.findByEmail("otro@test.local")).thenReturn(Optional.ofNullable(null));

            assertSame(stored, userService.findByEmail("ana@test.local"));
            assertNotFound("Usuario no encontrado", () -> userService.findByEmail("otro@test.local"));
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
        @DisplayName("S-6 corregido: guarda la contraseña con PBKDF2 (ADR-012), no SHA-256")
        void hasheaConPbkdf2() {
            when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

            User result = userService.create(new User(null, "Ana", "ana@test.local", "123456"));

            assertTrue(result.getPassword().startsWith("pbkdf2-sha256$"));
            assertNotEquals("8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92", result.getPassword());
            assertTrue(passwordHasher.matches("123456", result.getPassword()));
        }

        @Test
        @DisplayName("createWithoutPassword (OAuth, S-7): guarda sin contraseña y no hashea nada")
        void sinContrasena() {
            when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
            clearInvocations(passwordHasher); // el setUp hashea la contraseña del usuario guardado

            User result = userService.createWithoutPassword(new User(null, "Ana", "ana@test.local", "OAUTH_USER"));

            assertNull(result.getPassword());
            verify(passwordHasher, never()).hash(any());
        }

        @Test
        @DisplayName("B-6 corregido: con un correo ya registrado responde 409 y no guarda (ADR-018)")
        void correoRepetido() {
            when(userRepository.findByEmail("ana@test.local")).thenReturn(Optional.of(stored));

            assertConflict("El correo ya está registrado",
                    () -> userService.create(new User(null, "Otra", "ana@test.local", "123456")));
            verify(userRepository, never()).save(any());
        }

        @Test
        @DisplayName("B-6 corregido: el correo se guarda sin espacios y en minúsculas, y se busca así")
        void normalizaElCorreo() {
            when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

            User result = userService.create(new User(null, "Ana", "  Ana@Test.LOCAL ", "123456"));

            assertEquals("ana@test.local", result.getEmail());
            verify(userRepository).findByEmail("ana@test.local");
        }

        @Test
        @DisplayName("B-6 corregido: una variante en mayúsculas de un correo registrado también es 409")
        void varianteEnMayusculas() {
            when(userRepository.findByEmail("ana@test.local")).thenReturn(Optional.of(stored));

            assertConflict("El correo ya está registrado",
                    () -> userService.create(new User(null, "Otra", "ANA@test.local", "123456")));
        }

        @Test
        @DisplayName("ADR-019: sin correo (ausente o en blanco) responde 400 y no guarda; antes creaba un usuario sin correo")
        void sinCorreo() {
            assertInvalidRequest("El correo es obligatorio", () -> userService.create(new User(null, "x", null, "123456")));
            assertInvalidRequest("El correo es obligatorio", () -> userService.create(new User(null, "x", "  ", "123456")));
            assertInvalidRequest("El correo es obligatorio",
                    () -> userService.createWithoutPassword(new User(null, "x", null, null)));
            verify(userRepository, never()).save(any());
        }

        @Test
        @DisplayName("ADR-019: sin contraseña (ausente o en blanco) responde 400 y no guarda; antes, 500 (NullPointerException)")
        void sinContrasenaAlCrear() {
            assertInvalidRequest("La contraseña es obligatoria", () -> userService.create(new User(null, "x", "x@test.local", null)));
            assertInvalidRequest("La contraseña es obligatoria", () -> userService.create(new User(null, "x", "x@test.local", " ")));
            verify(userRepository, never()).save(any());
        }

        @Test
        @DisplayName("B-6 corregido: createWithoutPassword (OAuth) tampoco duplica un correo")
        void oauthCorreoRepetido() {
            when(userRepository.findByEmail("ana@test.local")).thenReturn(Optional.of(stored));

            assertConflict("El correo ya está registrado",
                    () -> userService.createWithoutPassword(new User(null, "Ana", "Ana@test.local", null)));
            verify(userRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("update")
    class Update {

        @Test
        @DisplayName("actualiza nombre y correo")
        void actualizaNombreYCorreo() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));

            User response = userService.update(USER_ID, new User(null, "Ana María", "nueva@test.local", "Clave123"));

            assertEquals("Ana María", response.getName());
            assertEquals("nueva@test.local", response.getEmail());
            verify(userRepository).save(stored);
        }

        @Test
        @DisplayName("P-4 corregido: si recibe el hash actual (como hace el perfil del front) la contraseña no cambia")
        void reenviarElHashNoCambiaLaContrasena() {
            String hashActual = stored.getPassword();
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));

            User result = userService.update(USER_ID, new User(null, "Ana", "ana@test.local", hashActual));

            assertEquals(hashActual, result.getPassword());
        }

        @Test
        @DisplayName("P-4 corregido: con password null o cualquier otra, guarda nombre y correo y no toca la contraseña")
        void passwordIgnorada() {
            String hashActual = stored.getPassword();
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));

            userService.update(USER_ID, new User(null, "Ana", "ana@test.local", null));
            userService.update(USER_ID, new User(null, "Ana", "ana@test.local", "OtraClave"));

            assertEquals(hashActual, stored.getPassword());
            verify(userRepository, times(2)).save(stored);
        }

        @Test
        @DisplayName("P-1 corregido: un usuario no puede actualizar a otro: 404 y no guarda")
        void noActualizaAOtro() {
            User otro = new User("otro-id", "Luis", "luis@test.local", "hash");
            when(userRepository.findById("otro-id")).thenReturn(Optional.of(otro));
            actor.as(USER_ID, "Patient");

            assertNotFound("Usuario no encontrado",
                    () -> userService.update("otro-id", new User(null, "Hackeado", "atacante@test.local", "nueva")));
            assertEquals("luis@test.local", otro.getEmail());
            verify(userRepository, never()).save(any());
        }

        @Test
        @DisplayName("id inexistente: \"Usuario no encontrado\"")
        void inexistente() {
            when(userRepository.findById("x")).thenReturn(Optional.empty());

            assertNotFound("Usuario no encontrado", () -> userService.update("x", new User()));
        }
        @Test
        @DisplayName("B-6 corregido: poner el correo de otro usuario responde 409 y no cambia nada (antes la víctima perdía el login)")
        void correoDeOtro() {
            User otro = new User("otro-id", "Luis", "luis@test.local", "hash");
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));
            when(userRepository.findByEmail("luis@test.local")).thenReturn(Optional.of(otro));
            actor.as(USER_ID, "Patient");

            assertConflict("El correo ya está registrado",
                    () -> userService.update(USER_ID, new User(null, "Ana", "Luis@Test.local", null)));
            assertEquals("ana@test.local", stored.getEmail());
            assertEquals("Ana", stored.getName());
            verify(userRepository, never()).save(any());
        }

        @Test
        @DisplayName("ADR-019: sin correo responde 400 y no cambia nada; antes le borraba el correo y el usuario perdía el login")
        void sinCorreoAlActualizar() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));

            assertInvalidRequest("El correo es obligatorio", () -> userService.update(USER_ID, new User(null, "Ana María", null, null)));
            assertEquals("ana@test.local", stored.getEmail());
            assertEquals("Ana", stored.getName());
            verify(userRepository, never()).save(any());
        }

        @Test
        @DisplayName("B-6 corregido: guardar su propio correo (aunque cambie mayúsculas o espacios) no es conflicto y se normaliza")
        void suPropioCorreo() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));
            when(userRepository.findByEmail("ana@test.local")).thenReturn(Optional.of(stored));

            User result = userService.update(USER_ID, new User(null, "Ana María", " ANA@test.local", null));

            assertEquals("ana@test.local", result.getEmail());
            assertEquals("Ana María", result.getName());
            verify(userRepository).save(stored);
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
            when(clinicalRelationChecker.hasClinicalRelation(USER_ID)).thenReturn(false);
            when(profileRepository.findByUserId(USER_ID)).thenReturn(Optional.ofNullable(profile));
            when(userRoleRepository.findByUserId(USER_ID)).thenReturn(roles);

            assertDoesNotThrow(() -> userService.delete(USER_ID));
            verify(profileRepository).delete(profile);
            verify(userRoleRepository).deleteAll(roles);
            verify(userRepository).delete(stored);
        }

        @Test
        @DisplayName("B-11 corregido: borra también sus sesiones y sus fotos; el usuario se borra después de lo suyo y las fotos al final")
        void borraSesionesYFotos() {
            Profile profile = new Profile("pr-1", null, "http://x/photos/vieja.png");
            List<Session> sessions = List.of(new Session("s-1"), new Session("s-2"));
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));
            when(clinicalRelationChecker.hasClinicalRelation(USER_ID)).thenReturn(false);
            when(profileRepository.findByUserId(USER_ID)).thenReturn(Optional.of(profile));
            when(sessionRepository.findByUserId(USER_ID)).thenReturn(sessions);

            userService.delete(USER_ID);

            var order = inOrder(profileRepository, sessionRepository, userRepository, photoService);
            order.verify(profileRepository).delete(profile);
            order.verify(sessionRepository).deleteAll(sessions);
            order.verify(userRepository).delete(stored);
            verify(passwordResetRepository).discard(USER_ID); // ADR-025
            order.verify(photoService).discardAllOf(USER_ID, "http://x/photos/vieja.png");
        }

        @Test
        @DisplayName("B-11: sin perfil ni sesiones borra el usuario y sus fotos subidas")
        void sinPerfilNiSesiones() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));
            when(clinicalRelationChecker.hasClinicalRelation(USER_ID)).thenReturn(false);
            when(sessionRepository.findByUserId(USER_ID)).thenReturn(List.of());

            userService.delete(USER_ID);

            verify(sessionRepository, never()).deleteAll(any());
            verify(userRepository).delete(stored);
            verify(photoService).discardAllOf(USER_ID, null);
        }

        @Test
        @DisplayName("con relación clínica responde error y no borra nada")
        void conRelacion() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));
            when(clinicalRelationChecker.hasClinicalRelation(USER_ID)).thenReturn(true);

            assertConflict("No se puede eliminar el usuario porque tiene un Doctor o Paciente asociado en el sistema", () -> userService.delete(USER_ID));
            verify(userRepository, never()).delete(any());
            verifyNoInteractions(profileRepository, userRoleRepository, sessionRepository, photoService);
        }

        @Test
        @DisplayName("B-1 corregido: si ms-clasificator no responde, 503 y no borra nada")
        void clasificatorNoDisponible() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));
            when(clinicalRelationChecker.hasClinicalRelation(USER_ID)).thenThrow(new ExternalServiceException("caído"));

            assertUnavailable("caído", () -> userService.delete(USER_ID));
            verify(userRepository, never()).delete(any());
            verifyNoInteractions(profileRepository, userRoleRepository, sessionRepository, photoService);
        }

        @Test
        @DisplayName("id inexistente: \"Usuario no encontrado\"")
        void inexistente() {
            when(userRepository.findById("x")).thenReturn(Optional.empty());

            assertNotFound("Usuario no encontrado", () -> userService.delete("x"));
            verifyNoInteractions(clinicalRelationChecker);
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

            assertDoesNotThrow(() -> userService.addProfile(USER_ID, "pr-1"));
            assertSame(stored, profile.getUser());
            verify(profileRepository).save(profile);
        }

        @Test
        @DisplayName("B-8 corregido: addProfile con un usuario que ya tiene otro perfil responde 409 y no cambia nada")
        void addProfileSegundo() {
            Profile profile = new Profile("pr-1", null, null);
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));
            when(profileRepository.findById("pr-1")).thenReturn(Optional.of(profile));
            when(profileRepository.findByUserId(USER_ID)).thenReturn(Optional.of(new Profile("pr-0", null, null)));

            assertConflict("El usuario ya tiene un perfil", () -> userService.addProfile(USER_ID, "pr-1"));
            assertNull(profile.getUser());
            verify(profileRepository, never()).save(any());
        }

        @Test
        @DisplayName("addProfile del perfil que ya es suyo no es conflicto")
        void addProfileElMismo() {
            Profile profile = new Profile("pr-1", null, null);
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));
            when(profileRepository.findById("pr-1")).thenReturn(Optional.of(profile));
            when(profileRepository.findByUserId(USER_ID)).thenReturn(Optional.of(profile));

            assertDoesNotThrow(() -> userService.addProfile(USER_ID, "pr-1"));
            verify(profileRepository).save(profile);
        }

        @Test
        @DisplayName("removeProfile desliga el perfil")
        void removeProfile() {
            Profile profile = new Profile("pr-1", null, null);
            profile.setUser(stored);
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));
            when(profileRepository.findById("pr-1")).thenReturn(Optional.of(profile));

            assertDoesNotThrow(() -> userService.removeProfile(USER_ID, "pr-1"));
            assertNull(profile.getUser());
        }

        @Test
        @DisplayName("addSession / removeSession ligan y desligan la sesión")
        void sesiones() {
            Session session = new Session();
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));
            when(sessionRepository.findById("s-1")).thenReturn(Optional.of(session));

            assertDoesNotThrow(() -> userService.addSession(USER_ID, "s-1"));
            assertSame(stored, session.getUser());
            assertDoesNotThrow(() -> userService.removeSession(USER_ID, "s-1"));
            assertNull(session.getUser());
        }

        @Test
        @DisplayName("si falta el usuario o el perfil/sesión responde error")
        void faltantes() {
            when(userRepository.findById("x")).thenReturn(Optional.empty());
            when(profileRepository.findById("pr-1")).thenReturn(Optional.empty());
            when(sessionRepository.findById("s-1")).thenReturn(Optional.empty());

            assertNotFound("Usuario o perfil no encontrado", () -> userService.addProfile("x", "pr-1"));
            assertNotFound("Usuario o perfil no encontrado", () -> userService.removeProfile("x", "pr-1"));
            assertNotFound("Usuario o sesión no encontrado", () -> userService.addSession("x", "s-1"));
            assertNotFound("Usuario o sesión no encontrado", () -> userService.removeSession("x", "s-1"));
        }
    }

    @Nested
    @DisplayName("pertenencia (ADR-008)")
    class Pertenencia {

        private final User otro = new User("otro-id", "Luis", "luis@test.local", "hash");

        @Test
        @DisplayName("el dueño lee y actualiza su usuario")
        void dueno() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));
            when(userRepository.findByEmail("ana@test.local")).thenReturn(Optional.of(stored));
            actor.as(USER_ID, "Patient");

            assertSame(stored, userService.findById(USER_ID));
            assertSame(stored, userService.findByEmail("ana@test.local"));
            assertDoesNotThrow(() -> userService.update(USER_ID, new User(null, "Ana María", "ana@test.local", "Clave123")));
        }

        @Test
        @DisplayName("P-1 corregido: un usuario ajeno responde igual que uno inexistente (404)")
        void ajeno() {
            when(userRepository.findById("otro-id")).thenReturn(Optional.of(otro));
            when(userRepository.findByEmail("luis@test.local")).thenReturn(Optional.of(otro));
            actor.as(USER_ID, "Patient", "Doctor");

            assertNotFound("Usuario no encontrado", () -> userService.findById("otro-id"));
            assertNotFound("Usuario no encontrado", () -> userService.findByEmail("luis@test.local"));
        }

        @Test
        @DisplayName("el listado es solo para administradores")
        void listado() {
            actor.as(USER_ID, "Doctor");

            assertNotFound("Usuario no encontrado", () -> userService.find());
            verify(userRepository, never()).findAll();
        }

        @Test
        @DisplayName("admin y security-admin leen y actualizan cualquier usuario")
        void administradores() {
            when(userRepository.findById("otro-id")).thenReturn(Optional.of(otro));

            for (String role : new String[]{"admin", "security-admin"}) {
                actor.as(USER_ID, "Patient", role);
                assertSame(otro, userService.findById("otro-id"), role);
            }
        }

        @Test
        @DisplayName("sin usuario en la petición no pasa nadie")
        void sinActor() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));
            actor.none();

            assertNotFound("Usuario no encontrado", () -> userService.findById(USER_ID));
        }
    }

    @Nested
    @DisplayName("changePassword (ADR-009)")
    class ChangePassword {

        @Test
        @DisplayName("el dueño cambia su contraseña: se hashea una sola vez")
        void dueno() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));
            actor.as(USER_ID, "Patient");

            userService.changePassword(USER_ID, "Nueva123");

            verify(passwordHasher).hash("Nueva123");
            assertTrue(passwordHasher.matches("Nueva123", stored.getPassword()));
            verify(userRepository).save(stored);
        }

        @Test
        @DisplayName("un administrador cambia la de otro usuario")
        void administrador() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));
            actor.as("otro-id", "security-admin");

            userService.changePassword(USER_ID, "Nueva123");

            assertTrue(passwordHasher.matches("Nueva123", stored.getPassword()));
        }

        @Test
        @DisplayName("ADR-008: la de otro usuario responde 404 y no la cambia")
        void ajeno() {
            String hashActual = stored.getPassword();
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));
            actor.as("otro-id", "Patient");

            assertNotFound("Usuario no encontrado", () -> userService.changePassword(USER_ID, "Nueva123"));
            assertEquals(hashActual, stored.getPassword());
            verify(userRepository, never()).save(any());
        }

        @Test
        @DisplayName("vacía o nula: 400 \"La contraseña es obligatoria\" y no la cambia")
        void vacia() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));

            assertInvalidRequest("La contraseña es obligatoria", () -> userService.changePassword(USER_ID, null));
            assertInvalidRequest("La contraseña es obligatoria", () -> userService.changePassword(USER_ID, "  "));
            verify(userRepository, never()).save(any());
        }

        @Test
        @DisplayName("id inexistente: 404")
        void inexistente() {
            when(userRepository.findById("x")).thenReturn(Optional.empty());

            assertNotFound("Usuario no encontrado", () -> userService.changePassword("x", "Nueva123"));
        }

        @Test
        @DisplayName("S-5 y ADR-025: desde una sesión de recuperar contraseña cierra todas las sesiones del usuario, también esa")
        void desdeSesionDeReset() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));
            actor.asPasswordReset(USER_ID, "s-9");

            userService.changePassword(USER_ID, "Nueva123");

            assertTrue(passwordHasher.matches("Nueva123", stored.getPassword()));
            verify(userSessions).closeAllExcept(USER_ID, null);
        }

        @Test
        @DisplayName("ADR-025: desde su sesión de login cierra las demás sesiones del usuario y conserva esa")
        void desdeSuSesionDeLogin() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));
            actor.withSession(USER_ID, "s-login", "patient");

            userService.changePassword(USER_ID, "Nueva123");

            verify(userSessions).closeAllExcept(USER_ID, "s-login");
        }

        @Test
        @DisplayName("ADR-025: si la cambia un administrador se cierran todas las sesiones del usuario (no conserva la del admin)")
        void cambiaUnAdministrador() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(stored));
            actor.withSession("admin-1", "s-admin", "admin");

            userService.changePassword(USER_ID, "Nueva123");

            verify(userSessions).closeAllExcept(USER_ID, null);
        }
    }
}
