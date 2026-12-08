package backend.ms_security.auth.api;

import backend.ms_security.auth.application.SecurityService;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.shared.api.ApiResponse;
import backend.ms_security.user.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Contrato HTTP de POST /api/public/security/register (ADR-014, S-1).
 */
class SecurityControllerRegisterTest {

    private SecurityService securityService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        securityService = mock(SecurityService.class);
        SecurityController controller = new SecurityController();
        ReflectionTestUtils.setField(controller, "theSecurityService", securityService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    @DisplayName("S-1: el defaultRoleId del cliente se acepta pero se ignora; el servicio no lo recibe")
    void ignoraElRolDelCliente() throws Exception {
        when(securityService.register(any(User.class)))
                .thenReturn(ApiResponse.success(new Session(), "Usuario registrado correctamente con role por defecto"));

        mockMvc.perform(post("/api/public/security/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"user\":{\"name\":\"Ana\",\"email\":\"ana@test.local\",\"password\":\"Clave123\"},"
                                + "\"defaultRoleId\":\"id-del-rol-admin\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(securityService).register(captor.capture());
        assertEquals("ana@test.local", captor.getValue().getEmail());
        verifyNoMoreInteractions(securityService);
    }

    @Test
    @DisplayName("si el registro falla responde 400 con el mensaje del servicio")
    void fallo() throws Exception {
        when(securityService.register(any(User.class))).thenReturn(ApiResponse.error("El correo ya está registrado"));

        mockMvc.perform(post("/api/public/security/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"user\":{\"name\":\"Ana\",\"email\":\"ana@test.local\",\"password\":\"Clave123\"}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("El correo ya está registrado"));
    }
}
