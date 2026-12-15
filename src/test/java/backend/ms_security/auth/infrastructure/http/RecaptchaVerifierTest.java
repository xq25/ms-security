package backend.ms_security.auth.infrastructure.http;

import backend.ms_security.support.LogCapture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import static backend.ms_security.support.DomainAssertions.assertUnavailable;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** Verificación del captcha con Google reCAPTCHA v3 (ADR-007). */
class RecaptchaVerifierTest {

    private static final String SECRET = "clave-secreta";
    private static final String URL = "https://www.google.com/recaptcha/api/siteverify?secret=" + SECRET + "&response=tk";
    private static final String MESSAGE = "No fue posible validar el captcha. Intenta más tarde.";

    private RecaptchaVerifier verifier;
    private MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        verifier = new RecaptchaVerifier(SECRET);
        RestTemplate restTemplate = (RestTemplate) ReflectionTestUtils.getField(verifier, "restTemplate");
        server = MockRestServiceServer.bindTo(restTemplate).build();
    }

    private void respond(String json) {
        server.expect(requestTo(URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
    }

    @Test
    @DisplayName("score >= 0.5 es válido")
    void humano() {
        respond("{\"success\":true,\"score\":0.9}");

        assertTrue(verifier.verify("tk"));
        server.verify();
    }

    @Test
    @DisplayName("score entero (1) también se lee")
    void scoreEntero() {
        respond("{\"success\":true,\"score\":1}");

        assertTrue(verifier.verify("tk"));
    }

    @Test
    @DisplayName("score < 0.5 no es válido (401 en el login)")
    void bot() {
        respond("{\"success\":true,\"score\":0.1}");

        assertFalse(verifier.verify("tk"));
    }

    @Test
    @DisplayName("success:false (token inválido o vencido) no es válido (401 en el login)")
    void rechazado() {
        respond("{\"success\":false,\"error-codes\":[\"invalid-input-response\"]}");

        assertFalse(verifier.verify("tk"));
    }

    @Test
    @DisplayName("ADR-007: si Google responde con error lanza ExternalServiceException (503)")
    void errorDelServidor() {
        server.expect(requestTo(URL)).andRespond(withServerError());

        assertUnavailable(MESSAGE, () -> verifier.verify("tk"));
    }

    @Test
    @DisplayName("ADR-007: si Google no responde (red) lanza ExternalServiceException")
    void sinRed() {
        server.expect(requestTo(URL)).andRespond(request -> { throw new java.net.ConnectException("refused"); });

        assertUnavailable(MESSAGE, () -> verifier.verify("tk"));
    }

    @Test
    @DisplayName("ADR-007: una respuesta sin success o sin score es ilegible: ExternalServiceException")
    void ilegible() {
        respond("{\"foo\":1}");
        assertUnavailable(MESSAGE, () -> verifier.verify("tk"));

        server.reset();
        respond("{\"success\":true}");
        assertUnavailable(MESSAGE, () -> verifier.verify("tk"));
    }

    @Test
    @DisplayName("S-8: el fallo no registra la URL, que lleva la clave secreta")
    void falloSinSecreto() {
        server.expect(requestTo(URL)).andRespond(withServerError());

        try (LogCapture logs = LogCapture.of(RecaptchaVerifier.class)) {
            assertUnavailable(MESSAGE, () -> verifier.verify("tk"));

            assertFalse(logs.text().contains(SECRET), logs.text());
        }
    }
}
