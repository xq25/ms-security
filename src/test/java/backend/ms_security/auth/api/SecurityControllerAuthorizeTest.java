package backend.ms_security.auth.api;

import backend.ms_security.access.application.AuthorizationDecision;
import backend.ms_security.access.application.ValidationResult;
import backend.ms_security.access.application.ValidatorsService;
import backend.ms_security.auth.application.SecurityService;
import backend.ms_security.user.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas del contrato HTTP de POST /api/public/security/authorize (ADR-014, fase 1).
 * Se usa el controlador y el SecurityService reales; solo se simula ValidatorsService (la regla, probada aparte).
 */
class SecurityControllerAuthorizeTest {

    private static final String URL = "/api/public/security/authorize";
    private static final String USER_ID = "665f1c2a9b1e8a3d4c5b6a71";
    private static final String BODY = "{\"url\":\"/api/patients/12\",\"method\":\"GET\"}";

    private ValidatorsService validatorsService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        validatorsService = mock(ValidatorsService.class);
        SecurityService securityService = new SecurityService();
        ReflectionTestUtils.setField(securityService, "theValidatorService", validatorsService);
        SecurityController controller = new SecurityController();
        ReflectionTestUtils.setField(controller, "theSecurityService", securityService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    private void decision(ValidationResult result, User user, List<String> roles) {
        when(validatorsService.evaluateRolePermission(any(), eq("/api/patients/12"), eq("GET")))
                .thenReturn(new AuthorizationDecision(result, user, roles));
    }

    @Test
    void permitido() throws Exception {
        decision(ValidationResult.SUCCESS, new User(USER_ID, "Paciente", "p@test.local", null), List.of("Patient"));

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer x").content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Permiso concedido"))
                .andExpect(jsonPath("$.data.allowed").value(true))
                .andExpect(jsonPath("$.data.userId").value(USER_ID))
                .andExpect(jsonPath("$.data.roles", contains("Patient")));
    }

    @Test
    void sinPermiso_informaUsuarioYRoles() throws Exception {
        decision(ValidationResult.PERMISSION_DENIED, new User(USER_ID, "Paciente", "p@test.local", null), List.of("Patient"));

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer x").content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Permiso denegado"))
                .andExpect(jsonPath("$.data.allowed").value(false))
                .andExpect(jsonPath("$.data.userId").value(USER_ID))
                .andExpect(jsonPath("$.data.roles", contains("Patient")));
    }

    @Test
    void tokenInvalido_sinUsuarioNiRoles() throws Exception {
        decision(ValidationResult.INVALID_TOKEN, null, List.of());

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer x").content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Token inválido o usuario no encontrado"))
                .andExpect(jsonPath("$.data.allowed").value(false))
                .andExpect(jsonPath("$.data", hasKey("userId"))) // se envía "userId": null
                .andExpect(jsonPath("$.data.userId").value(nullValue()))
                .andExpect(jsonPath("$.data.roles", empty()));
    }
}
