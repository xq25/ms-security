package backend.ms_security.user.api;

import backend.ms_security.support.TestCurrentActor;
import backend.ms_security.user.application.port.out.UserRepository;
import backend.ms_security.user.application.ProfileService;
import backend.ms_security.user.domain.Profile;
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

    private ProfileRepository profileRepository;
    private MockMvc mockMvc;
    private final Profile profile = new Profile("p-1", "300", null);

    @BeforeEach
    void setUp() {
        profileRepository = mock(ProfileRepository.class);
        when(profileRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        mockMvc = MockMvcBuilders.standaloneSetup(new ProfileController(new ProfileService(profileRepository,
                mock(UserRepository.class),
                TestCurrentActor.admin().policy())))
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
    @DisplayName("POST /api/profiles → 201")
    void crear() throws Exception {
        mockMvc.perform(post("/api/profiles").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Perfil creado correctamente"))
                .andExpect(jsonPath("$.data.phone").value("3001234567"));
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
