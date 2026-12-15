package backend.ms_security.user.api;

import backend.ms_security.support.TestCurrentActor;
import backend.ms_security.user.application.port.out.UserRepository;
import backend.ms_security.user.application.PhotoService;
import backend.ms_security.user.application.ProfileService;
import backend.ms_security.user.domain.Profile;
import backend.ms_security.user.domain.User;
import backend.ms_security.user.application.port.out.ProfileRepository;
import backend.ms_security.shared.api.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Caracterización HTTP de /api/profiles (fase 2, ADR-005): controlador y servicio reales, repositorio simulado.
 */
class ProfileControllerTest {

    private static final String BODY = "{\"phone\":\"3001234567\",\"photo\":\"http://localhost/f.png\"}";

    private static final String BODY_ADMIN = "{\"phone\":\"3001234567\",\"photo\":\"http://localhost/f.png\",\"user\":{\"id\":\"u-1\"}}";

    private ProfileRepository profileRepository;
    private UserRepository userRepository;
    private MockMvc mockMvc;
    private final Profile profile = new Profile("p-1", "300", null);

    @BeforeEach
    void setUp() {
        profileRepository = mock(ProfileRepository.class);
        when(profileRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        userRepository = mock(UserRepository.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new ProfileController(new ProfileService(profileRepository,
                userRepository,
                TestCurrentActor.admin().policy(),
                mock(PhotoService.class))))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    @DisplayName("GET /api/profiles → 200")
    void listar() throws Exception {
        when(profileRepository.findAll()).thenReturn(List.of(profile));
        mockMvc.perform(get("/api/profiles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Perfiles obtenidos correctamente"))
                .andExpect(jsonPath("$.data[0].id").value("p-1"));
    }

    @Test
    @DisplayName("GET /api/profiles/{id} → 200 / 404")
    void buscar() throws Exception {
        when(profileRepository.findById("p-1")).thenReturn(Optional.of(profile));
        mockMvc.perform(get("/api/profiles/p-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Perfil encontrado"));
        mockMvc.perform(get("/api/profiles/x"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Perfil no encontrado"));
    }

    @Test
    @DisplayName("GET /api/profiles/user/{id} → 200 / 404")
    void buscarPorUsuario() throws Exception {
        when(profileRepository.findByUserId("u-1")).thenReturn(Optional.ofNullable(profile));
        mockMvc.perform(get("/api/profiles/user/u-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Perfil encontrado"));
        mockMvc.perform(get("/api/profiles/user/x"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Perfil no encontrado para ese usuario"));
    }

    @Test
    @DisplayName("POST /api/profiles → 201 (administrador, con el usuario en el cuerpo)")
    void crear() throws Exception {
        when(userRepository.findById("u-1")).thenReturn(Optional.of(new User("u-1", "Ana", "ana@test.local", "hash")));

        mockMvc.perform(post("/api/profiles").contentType(MediaType.APPLICATION_JSON).content(BODY_ADMIN))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Perfil creado correctamente"))
                .andExpect(jsonPath("$.data.phone").value("3001234567"));
    }

    @Test
    @DisplayName("B-8 corregido: POST /api/profiles → 409 si el usuario ya tiene perfil; 400 si un administrador no indica el usuario")
    void crearConflictos() throws Exception {
        when(userRepository.findById("u-1")).thenReturn(Optional.of(new User("u-1", "Ana", "ana@test.local", "hash")));
        when(profileRepository.findByUserId("u-1")).thenReturn(Optional.of(profile));

        mockMvc.perform(post("/api/profiles").contentType(MediaType.APPLICATION_JSON).content(BODY_ADMIN))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("El usuario ya tiene un perfil"));
        mockMvc.perform(post("/api/profiles").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("El usuario del perfil es obligatorio"));
    }

    @Test
    @DisplayName("PUT /api/profiles/{id} → 200 / 404")
    void actualizar() throws Exception {
        when(profileRepository.findById("p-1")).thenReturn(Optional.of(new Profile("p-1", "1", null)));
        mockMvc.perform(put("/api/profiles/p-1").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Perfil actualizado correctamente"))
                .andExpect(jsonPath("$.data.phone").value("3001234567"));
        mockMvc.perform(put("/api/profiles/x").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Perfil no encontrado"));
    }

    @Test
    @DisplayName("DELETE /api/profiles/{id} → 200 / 404")
    void borrar() throws Exception {
        when(profileRepository.findById("p-1")).thenReturn(Optional.of(profile));
        mockMvc.perform(delete("/api/profiles/p-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Perfil eliminado correctamente"))
                .andExpect(jsonPath("$.data").doesNotExist());
        mockMvc.perform(delete("/api/profiles/x"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Perfil no encontrado"));
    }
}
