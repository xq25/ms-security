package backend.ms_security.auth.infrastructure.http;

import backend.ms_security.support.LogCapture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import static backend.ms_security.support.DomainAssertions.assertUnavailable;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Llamada a ms-notifications (ADR-007) y correo enmascarado en el registro (S-8, ADR-015).
 */
class MsNotificationsSenderTest {

    private static final String BASE_URL = "http://ms-notifications:5000";
    private static final String MESSAGE = "No fue posible enviar el correo. Intenta más tarde.";

    private MsNotificationsSender sender;
    private MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        sender = new MsNotificationsSender(BASE_URL);
        RestTemplate restTemplate = (RestTemplate) ReflectionTestUtils.getField(sender, "restTemplate");
        server = MockRestServiceServer.bindTo(restTemplate).build();
    }

    @Test
    @DisplayName("envía POST {notifications.url}/send-email con email y body")
    void envia() {
        server.expect(requestTo(BASE_URL + "/send-email"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.email").value("ana@test.local"))
                .andExpect(jsonPath("$.body").value("Hola"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertDoesNotThrow(() -> sender.send("ana@test.local", "Hola"));
        server.verify();
    }

    @Test
    @DisplayName("ADR-007: si ms-notifications responde con error lanza ExternalServiceException")
    void errorDelServidor() {
        server.expect(requestTo(BASE_URL + "/send-email")).andRespond(withServerError());

        assertUnavailable(MESSAGE, () -> sender.send("ana@test.local", "Hola"));
    }

    @Test
    @DisplayName("ADR-007: si ms-notifications no responde (red) lanza ExternalServiceException")
    void sinRed() {
        server.expect(requestTo(BASE_URL + "/send-email"))
                .andRespond(request -> { throw new java.net.ConnectException("refused"); });

        assertUnavailable(MESSAGE, () -> sender.send("ana@test.local", "Hola"));
    }

    @Test
    @DisplayName("S-8: el fallo no registra el cuerpo (puede llevar el código 2FA) ni el correo completo")
    void falloSinSecretos() {
        server.expect(requestTo(BASE_URL + "/send-email")).andRespond(withServerError().body("codigo 001234"));

        try (LogCapture logs = LogCapture.of(MsNotificationsSender.class)) {
            assertUnavailable(MESSAGE, () -> sender.send("ana@test.local", "Tu código es 001234"));

            assertFalse(logs.text().contains("001234"), logs.text());
            assertFalse(logs.text().contains("ana@test.local"), logs.text());
        }
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @DisplayName("maskEmail deja la primera letra y el dominio")
    @CsvSource({
            "ana@test.local, a***@test.local",
            "a@gmail.com, a***@gmail.com",
            "sin-arroba, ***",
            "@dominio.com, ***"
    })
    void enmascara(String email, String expected) {
        assertEquals(expected, MsNotificationsSender.maskEmail(email));
    }
}
