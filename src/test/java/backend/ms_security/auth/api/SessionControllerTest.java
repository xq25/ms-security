package backend.ms_security.auth.api;

import backend.ms_security.auth.application.SessionService;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.auth.application.port.out.SessionRepository;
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
 * S-9 corregido (ADR-015): sin token ni código 2FA, y sin POST ni PUT; ApiExposureTest lo revisa también.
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
                .andExpect(jsonPath("$.data[0].id").value("s-1"))
                .andExpect(jsonPath("$.data[0].token").doesNotExist())
                .andExpect(jsonPath("$.data[0].code2FA").doesNotExist());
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
    @DisplayName("S-9: POST y PUT /api/sessions ya no existen (405); no se guarda nada")
    void sinCrearNiEditar() throws Exception {
        mockMvc.perform(post("/api/sessions").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isMethodNotAllowed());
        mockMvc.perform(put("/api/sessions/s-1").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isMethodNotAllowed());
        verify(sessionRepository, never()).save(any());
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
