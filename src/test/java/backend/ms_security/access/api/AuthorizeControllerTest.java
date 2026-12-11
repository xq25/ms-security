package backend.ms_security.access.api;

import backend.ms_security.access.application.AuthorizationDecision;
import backend.ms_security.access.application.AuthorizationService;
import backend.ms_security.access.application.ValidationResult;
import backend.ms_security.user.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Contrato HTTP de POST /api/public/security/authorize (ADR-014, plan 7.1: lo usa ms-clasificator) y de
 * permissions-validation (lo usa el front). Controlador real; se simula AuthorizationService (la regla,
 * probada en AuthorizationServiceTest). Antes: SecurityControllerAuthorizeTest y SecurityServiceTest.
 */
class AuthorizeControllerTest {

    private static final String USER_ID = "665f1c2a9b1e8a3d4c5b6a71";
    private static final String BODY = "{\"url\":\"/api/patients/12\",\"method\":\"GET\"}";

    private AuthorizationService authorizationService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        authorizationService = mock(AuthorizationService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new AuthorizeController(authorizationService)).build();
    }

    /** El token que llega a la regla es el de la cabecera, sin "Bearer ". */
    private void decision(ValidationResult result, User user, List<String> roles) {
        when(authorizationService.evaluate("x", "/api/patients/12", "GET"))
                .thenReturn(new AuthorizationDecision(result, user, roles));
    }

    private User patient() {
        return new User(USER_ID, "Paciente", "p@test.local", null);
    }

    @Nested
    @DisplayName("POST authorize")
    class Authorize {

        private static final String URL = "/api/public/security/authorize";

        @Test
        void permitido() throws Exception {
            decision(ValidationResult.SUCCESS, patient(), List.of("Patient"));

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
            decision(ValidationResult.PERMISSION_DENIED, patient(), List.of("Patient"));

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

        @Test
        @DisplayName("sin cabecera Authorization la regla recibe token null y responde 200 con allowed=false")
        void sinCabecera() throws Exception {
            when(authorizationService.evaluate(null, "/api/patients/12", "GET"))
                    .thenReturn(AuthorizationDecision.invalidToken());

            mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(BODY))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.allowed").value(false))
                    .andExpect(jsonPath("$.data.userId").value(nullValue()));
        }
    }

    @Nested
    @DisplayName("POST permissions-validation")
    class PermissionsValidation {

        private static final String URL = "/api/public/security/permissions-validation";

        @Test
        @DisplayName("permitido: 200, success=true, data=true")
        void permitido() throws Exception {
            decision(ValidationResult.SUCCESS, patient(), List.of("Patient"));

            mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                            .header("Authorization", "Bearer x").content(BODY))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data").value(true))
                    .andExpect(jsonPath("$.message").value("Permiso concedido"));
        }

        @Test
        @DisplayName("denegado: 200, success=true, data=false")
        void denegado() throws Exception {
            decision(ValidationResult.PERMISSION_DENIED, patient(), List.of("Patient"));

            mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                            .header("Authorization", "Bearer x").content(BODY))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data").value(false))
                    .andExpect(jsonPath("$.message").value("Permiso denegado"));
        }

        @Test
        @DisplayName("token inválido: 200, success=true, data=false")
        void tokenInvalido() throws Exception {
            decision(ValidationResult.INVALID_TOKEN, null, List.of());

            mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                            .header("Authorization", "Bearer x").content(BODY))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data").value(false))
                    .andExpect(jsonPath("$.message").value("Token inválido o usuario no encontrado"));
        }
    }
}
