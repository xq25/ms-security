package backend.ms_security.user.api;

import backend.ms_security.support.TestCurrentActor;
import backend.ms_security.access.application.port.out.UserRoleRepository;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.auth.infrastructure.crypto.Pbkdf2PasswordHasher;
import backend.ms_security.auth.application.PasswordResetSessions;
import backend.ms_security.auth.application.port.out.PasswordResetRepository;
import backend.ms_security.auth.application.port.out.SessionRepository;
import backend.ms_security.user.application.PhotoService;
import backend.ms_security.user.application.UserService;
import backend.ms_security.user.domain.Profile;
import backend.ms_security.user.domain.User;
import backend.ms_security.user.application.port.out.ClinicalRelationChecker;
import backend.ms_security.user.application.port.out.ProfileRepository;
import backend.ms_security.user.application.port.out.UserRepository;
import backend.ms_security.shared.api.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Caracterización HTTP de /api/users (fase 2, ADR-005): controlador y servicio reales, repositorios y
 * ms-clasificator simulados. Fija código, success y message de cada ruta.
 */
class UserControllerTest {

    private static final Pbkdf2PasswordHasher HASHER = new Pbkdf2PasswordHasher(1_000);

    private static final String BODY = "{\"name\":\"Ana\",\"email\":\"ana@test.local\",\"password\":\"Clave123\"}";

    private UserRepository userRepository;
    private ProfileRepository profileRepository;
    private SessionRepository sessionRepository;
    private ClinicalRelationChecker clinicalRelationChecker;
    private MockMvc mockMvc;
    private final User user = new User("u-1", "Ana", "ana@test.local", "hash");

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        profileRepository = mock(ProfileRepository.class);
        sessionRepository = mock(SessionRepository.class);
        clinicalRelationChecker = mock(ClinicalRelationChecker.class);
        when(userRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        UserService service = new UserService(userRepository, profileRepository, sessionRepository, mock(PasswordResetRepository.class), mock(PasswordResetSessions.class),
                mock(UserRoleRepository.class), HASHER, clinicalRelationChecker,
                TestCurrentActor.admin().policy(), mock(PhotoService.class));
        mockMvc = MockMvcBuilders.standaloneSetup(new UserController(service))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    @DisplayName("GET /api/users → 200")
    void listar() throws Exception {
        when(userRepository.findAll()).thenReturn(List.of(user));
        mockMvc.perform(get("/api/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Usuarios obtenidos correctamente"))
                .andExpect(jsonPath("$.data[0].email").value("ana@test.local"));
    }

    @Test
    @DisplayName("GET /api/users/{id} → 200 / 404")
    void buscarPorId() throws Exception {
        when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
        mockMvc.perform(get("/api/users/u-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Usuario encontrado"))
                .andExpect(jsonPath("$.data.id").value("u-1"));
        mockMvc.perform(get("/api/users/x"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Usuario no encontrado"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    @DisplayName("GET /api/users/email/{email} → 200 / 404")
    void buscarPorEmail() throws Exception {
        when(userRepository.findByEmail("ana@test.local")).thenReturn(Optional.ofNullable(user));
        mockMvc.perform(get("/api/users/email/ana@test.local"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Usuario encontrado"));
        mockMvc.perform(get("/api/users/email/nadie@test.local"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Usuario no encontrado"));
    }

    @Test
    @DisplayName("POST /api/users → 201; guarda la contraseña hasheada y no la devuelve (ADR-009)")
    void crear() throws Exception {
        mockMvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Usuario creado correctamente"))
                .andExpect(jsonPath("$.data.email").exists())
                .andExpect(jsonPath("$.data.password").doesNotExist());
        verify(userRepository).save(argThat(u -> HASHER.matches("Clave123", u.getPassword())));
    }

    @Test
    @DisplayName("PUT /api/users/{id}/password → 200; 400 si viene vacía; 404 si no existe")
    void cambiarContrasena() throws Exception {
        User stored = new User("u-1", "Ana", "ana@test.local", "h");
        when(userRepository.findById("u-1")).thenReturn(Optional.of(stored));

        mockMvc.perform(put("/api/users/u-1/password").contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"Nueva123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Contraseña actualizada correctamente"))
                .andExpect(jsonPath("$.data").doesNotExist());
        assertTrue(HASHER.matches("Nueva123", stored.getPassword()));

        mockMvc.perform(put("/api/users/u-1/password").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("La contraseña es obligatoria"));
        mockMvc.perform(put("/api/users/x/password").contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"Nueva123\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Usuario no encontrado"));
    }

    @Test
    @DisplayName("PUT /api/users/{id} → 200 / 404")
    void actualizar() throws Exception {
        when(userRepository.findById("u-1")).thenReturn(Optional.of(new User("u-1", "Viejo", "v@test.local", "h")));
        mockMvc.perform(put("/api/users/u-1").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Usuario actualizado correctamente"))
                .andExpect(jsonPath("$.data.name").value("Ana"));
        mockMvc.perform(put("/api/users/x").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Usuario no encontrado"));
    }

    @Test
    @DisplayName("DELETE /api/users/{id} → 200 sin relación en ms-clasificator")
    void borrar() throws Exception {
        when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
        mockMvc.perform(delete("/api/users/u-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Usuario eliminado correctamente"))
                .andExpect(jsonPath("$.data").doesNotExist());
        verify(userRepository).delete(user);
    }

    @Test
    @DisplayName("DELETE /api/users/{id} → 409 si tiene Doctor o Paciente en ms-clasificator")
    void borrarConRelacion() throws Exception {
        when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
        when(clinicalRelationChecker.hasClinicalRelation("u-1")).thenReturn(true);
        mockMvc.perform(delete("/api/users/u-1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message")
                        .value("No se puede eliminar el usuario porque tiene un Doctor o Paciente asociado en el sistema"));
        verify(userRepository, never()).delete(any());
    }

    @Test
    @DisplayName("DELETE /api/users/{id} → 404 si no existe")
    void borrarNoExiste() throws Exception {
        mockMvc.perform(delete("/api/users/x"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Usuario no encontrado"));
    }

    @Test
    @DisplayName("POST y DELETE {u}/profile/{p} → 200 / 404")
    void perfil() throws Exception {
        when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
        when(profileRepository.findById("p-1")).thenReturn(Optional.of(new Profile("p-1", "300", null)));
        mockMvc.perform(post("/api/users/u-1/profile/p-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Perfil asociado correctamente"));
        mockMvc.perform(delete("/api/users/u-1/profile/p-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Perfil desvinculado correctamente"));
        mockMvc.perform(post("/api/users/u-1/profile/x"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Usuario o perfil no encontrado"));
        mockMvc.perform(delete("/api/users/x/profile/p-1"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Usuario o perfil no encontrado"));
    }

    @Test
    @DisplayName("POST y DELETE {u}/session/{s} → 200 / 404")
    void sesion() throws Exception {
        when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
        when(sessionRepository.findById("s-1")).thenReturn(Optional.of(new Session("s-1")));
        mockMvc.perform(post("/api/users/u-1/session/s-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Sesión asociada correctamente"));
        mockMvc.perform(delete("/api/users/u-1/session/s-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Sesión desvinculada correctamente"));
        mockMvc.perform(post("/api/users/u-1/session/x"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Usuario o sesión no encontrado"));
        mockMvc.perform(delete("/api/users/x/session/s-1"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Usuario o sesión no encontrado"));
    }
}
