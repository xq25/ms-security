package backend.ms_security.auth.api;

import backend.ms_security.auth.application.SessionService;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.auth.infrastructure.persistence.SessionRepository;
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
 * Caracterización HTTP de /api/sessions (fase 2, ADR-005): controlador y servicio reales, repositorio simulado.
 * Que estas respuestas lleven token y código 2FA es S-9 y lo fija ApiExposureTest.
 */
class SessionControllerTest {

    private static final String BODY = "{\"token\":\"t\",\"code2FA\":\"001234\",\"active\":true}";

    private SessionRepository sessionRepository;
    private MockMvc mockMvc;
    private final Session session = new Session("s-1");

    @BeforeEach
    void setUp() {
        sessionRepository = mock(SessionRepository.class);
        when(sessionRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        mockMvc = MockMvcBuilders.standaloneSetup(new SessionController(new SessionService(sessionRepository)))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    @DisplayName("GET /api/sessions → 200")
    void listar() throws Exception {
        when(sessionRepository.findAll()).thenReturn(List.of(session));
        mockMvc.perform(get("/api/sessions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Sesiones obtenidas correctamente"))
                .andExpect(jsonPath("$.data[0].id").value("s-1"));
    }

    @Test
    @DisplayName("GET /api/sessions/{id} → 200 / 404")
    void buscar() throws Exception {
        when(sessionRepository.findById("s-1")).thenReturn(Optional.of(session));
        mockMvc.perform(get("/api/sessions/s-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Sesión encontrada"));
        mockMvc.perform(get("/api/sessions/x"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Sesión no encontrada"));
    }

    @Test
    @DisplayName("POST /api/sessions → 201")
    void crear() throws Exception {
        mockMvc.perform(post("/api/sessions").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Sesión creada correctamente"))
                .andExpect(jsonPath("$.data.token").value("t"));
    }

    @Test
    @DisplayName("PUT /api/sessions/{id} → 200 / 404")
    void actualizar() throws Exception {
        when(sessionRepository.findById("s-1")).thenReturn(Optional.of(new Session("s-1")));
        mockMvc.perform(put("/api/sessions/s-1").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Sesión actualizada correctamente"))
                .andExpect(jsonPath("$.data.active").value(true));
        mockMvc.perform(put("/api/sessions/x").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Sesión no encontrada"));
    }

    @Test
    @DisplayName("DELETE /api/sessions/{id} → 200 / 404")
    void borrar() throws Exception {
        when(sessionRepository.findById("s-1")).thenReturn(Optional.of(session));
        mockMvc.perform(delete("/api/sessions/s-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Sesión eliminada correctamente"))
                .andExpect(jsonPath("$.data").doesNotExist());
        mockMvc.perform(delete("/api/sessions/x"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Sesión no encontrada"));
    }
}
