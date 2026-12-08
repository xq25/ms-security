package backend.ms_security.platform.security;

import backend.ms_security.access.application.ValidationResult;
import backend.ms_security.access.application.ValidatorsService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Caracterización de SecurityInterceptor (ADR-005).
 * El cuerpo de error hoy no es ApiResponse: {status, error, message}.
 */
class SecurityInterceptorTest {

    private ValidatorsService validatorsService;
    private SecurityInterceptor interceptor;
    private MockHttpServletResponse response;

    @BeforeEach
    void setUp() {
        validatorsService = mock(ValidatorsService.class);
        interceptor = new SecurityInterceptor();
        ReflectionTestUtils.setField(interceptor, "validatorService", validatorsService);
        response = new MockHttpServletResponse();
    }

    private MockHttpServletRequest request(String method, String uri) {
        return new MockHttpServletRequest(method, uri);
    }

    private JsonNode body() throws Exception {
        return new ObjectMapper().readTree(response.getContentAsString());
    }

    @Test
    @DisplayName("OPTIONS (preflight CORS) pasa sin validar")
    void preflight() throws Exception {
        assertTrue(interceptor.preHandle(request("OPTIONS", "/api/users"), response, new Object()));
        verifyNoInteractions(validatorsService);
    }

    @Test
    @DisplayName("con permiso deja pasar; valida la URI y el método de la petición")
    void permitido() throws Exception {
        MockHttpServletRequest request = request("GET", "/api/users/665f1c2a9b1e8a3d4c5b6a71");
        when(validatorsService.validationRolePermission(request, "/api/users/665f1c2a9b1e8a3d4c5b6a71", "GET"))
                .thenReturn(ValidationResult.SUCCESS);

        assertTrue(interceptor.preHandle(request, response, new Object()));
        assertEquals("", response.getContentAsString());
    }

    @Test
    @DisplayName("token inválido: 401 con {status, error, message}")
    void tokenInvalido() throws Exception {
        MockHttpServletRequest request = request("GET", "/api/users");
        when(validatorsService.validationRolePermission(request, "/api/users", "GET")).thenReturn(ValidationResult.INVALID_TOKEN);

        assertFalse(interceptor.preHandle(request, response, new Object()));

        assertEquals(401, response.getStatus());
        assertEquals("application/json;charset=UTF-8", response.getContentType());
        JsonNode body = body();
        assertEquals(401, body.get("status").asInt());
        assertEquals("INVALID_TOKEN", body.get("error").asText());
        assertEquals("Token inválido o sesión expirada.", body.get("message").asText());
    }

    @Test
    @DisplayName("sin permiso: 403 con {status, error, message}")
    void sinPermiso() throws Exception {
        MockHttpServletRequest request = request("DELETE", "/api/users/1");
        when(validatorsService.validationRolePermission(request, "/api/users/1", "DELETE")).thenReturn(ValidationResult.PERMISSION_DENIED);

        assertFalse(interceptor.preHandle(request, response, new Object()));

        assertEquals(403, response.getStatus());
        JsonNode body = body();
        assertEquals("PERMISSION_DENIED", body.get("error").asText());
        assertEquals("No tienes permiso para realizar esta acción.", body.get("message").asText());
    }
}
