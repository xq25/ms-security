package backend.ms_security.access.api;

import backend.ms_security.access.application.SecurityStats;
import backend.ms_security.access.application.SecurityStatsService;
import backend.ms_security.shared.api.GlobalExceptionHandler;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** GET /api/security-stats: solo conteos. */
class SecurityStatsControllerTest {

    @Test
    @DisplayName("GET /api/security-stats → 200 con los seis conteos")
    void resumen() throws Exception {
        SecurityStatsService service = mock(SecurityStatsService.class);
        when(service.get()).thenReturn(new SecurityStats(42, 5, 7, 5, 118, 2));
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new SecurityStatsController(service))
                .setControllerAdvice(new GlobalExceptionHandler()).build();

        mockMvc.perform(get("/api/security-stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Resumen de seguridad obtenido correctamente"))
                .andExpect(jsonPath("$.data.users").value(42))
                .andExpect(jsonPath("$.data.activeUsers").value(5))
                .andExpect(jsonPath("$.data.openSessions").value(7))
                .andExpect(jsonPath("$.data.roles").value(5))
                .andExpect(jsonPath("$.data.permissions").value(118))
                .andExpect(jsonPath("$.data.usersWithoutRole").value(2));
    }
}
