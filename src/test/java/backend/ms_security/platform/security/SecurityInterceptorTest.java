package backend.ms_security.platform.security;

import backend.ms_security.access.application.AuthorizationDecision;
import backend.ms_security.access.application.AuthorizationService;
import backend.ms_security.access.application.ValidationResult;
import backend.ms_security.access.application.port.out.Actor;
import backend.ms_security.user.domain.User;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Caracterización de SecurityInterceptor (ADR-005).
 * El cuerpo de error hoy no es ApiResponse: {status, error, message}.
 */
class SecurityInterceptorTest {

    private AuthorizationService authorizationService;
    private SecurityInterceptor interceptor;
    private MockHttpServletResponse response;

    @BeforeEach
    void setUp() {
        authorizationService = mock(AuthorizationService.class);
        interceptor = new SecurityInterceptor(authorizationService);
        response = new MockHttpServletResponse();
    }

    private MockHttpServletRequest request(String method, String uri) {
        return new MockHttpServletRequest(method, uri);
    }

    // Con SUCCESS siempre hay usuario: AuthorizationService solo concede permiso a un token válido.
    private static AuthorizationDecision decision(ValidationResult result) {
        User user = result == ValidationResult.INVALID_TOKEN ? null : new User("u-1", "Ana", "ana@test.local", null);
        return new AuthorizationDecision(result, user, List.of("Patient"));
    }

    private JsonNode body() throws Exception {
        return new ObjectMapper().readTree(response.getContentAsString());
    }

    @Test
    @DisplayName("OPTIONS (preflight CORS) pasa sin validar")
    void preflight() throws Exception {
        assertTrue(interceptor.preHandle(request("OPTIONS", "/api/users"), response, new Object()));
        verifyNoInteractions(authorizationService);
    }

    @Test
    @DisplayName("con permiso deja pasar; valida el token de la cabecera, la URI y el método de la petición")
    void permitido() throws Exception {
        MockHttpServletRequest request = request("GET", "/api/users/665f1c2a9b1e8a3d4c5b6a71");
        request.addHeader("Authorization", "Bearer token-de-prueba");
        when(authorizationService.evaluate("token-de-prueba", "/api/users/665f1c2a9b1e8a3d4c5b6a71", "GET"))
                .thenReturn(decision(ValidationResult.SUCCESS));

        assertTrue(interceptor.preHandle(request, response, new Object()));
        assertEquals("", response.getContentAsString());
    }

    @Test
    @DisplayName("ADR-008: con permiso deja en la petición quién la hace (Actor), para la pertenencia")
    void guardaElActor() throws Exception {
        MockHttpServletRequest request = request("GET", "/api/profiles/user/u-1");
        request.addHeader("Authorization", "Bearer token-de-prueba");
        when(authorizationService.evaluate(any(), any(), any())).thenReturn(decision(ValidationResult.SUCCESS));

        interceptor.preHandle(request, response, new Object());

        assertEquals(new Actor("u-1", List.of("Patient")), request.getAttribute(RequestCurrentActor.ATTRIBUTE));
    }

    @Test
    @DisplayName("S-5: el Actor lleva la sesión y su alcance")
    void actorConSesion() throws Exception {
        MockHttpServletRequest request = request("PUT", "/api/users/u-1/password");
        request.addHeader("Authorization", "Bearer token-de-prueba");
        User user = new User("u-1", "Ana", "ana@test.local", null);
        when(authorizationService.evaluate(any(), any(), any())).thenReturn(
                new AuthorizationDecision(ValidationResult.SUCCESS, user, List.of(), "s-9", "password-reset"));

        interceptor.preHandle(request, response, new Object());

        Actor actor = (Actor) request.getAttribute(RequestCurrentActor.ATTRIBUTE);
        assertEquals(new Actor("u-1", List.of(), "s-9", "password-reset"), actor);
        assertTrue(actor.isPasswordReset());
    }

    @Test
    @DisplayName("ADR-008: sin permiso no deja Actor en la petición")
    void sinPermisoNoHayActor() throws Exception {
        MockHttpServletRequest request = request("GET", "/api/users");
        when(authorizationService.evaluate(any(), any(), any())).thenReturn(decision(ValidationResult.PERMISSION_DENIED));

        interceptor.preHandle(request, response, new Object());

        assertNull(request.getAttribute(RequestCurrentActor.ATTRIBUTE));
    }

    @Test
    @DisplayName("token inválido: 401 con {status, error, message}")
    void tokenInvalido() throws Exception {
        MockHttpServletRequest request = request("GET", "/api/users");
        when(authorizationService.evaluate(null, "/api/users", "GET")).thenReturn(decision(ValidationResult.INVALID_TOKEN));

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
        when(authorizationService.evaluate(null, "/api/users/1", "DELETE")).thenReturn(decision(ValidationResult.PERMISSION_DENIED));

        assertFalse(interceptor.preHandle(request, response, new Object()));

        assertEquals(403, response.getStatus());
        JsonNode body = body();
        assertEquals("PERMISSION_DENIED", body.get("error").asText());
        assertEquals("No tienes permiso para realizar esta acción.", body.get("message").asText());
    }
}
