package backend.ms_security.integration.infrastructure.http;

import backend.ms_security.auth.domain.PatientData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withUnauthorizedRequest;
import static backend.ms_security.support.DomainAssertions.assertInvalidRequest;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static backend.ms_security.support.DomainAssertions.assertUnavailable;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Contrato de la llamada saliente hacia ms-clasificator: GET {clasificator.url}/exist-relation/{userId}
 * (plan, 7.1; ADR-005, punto 3).
 */
class MsClasificatorClientTest {

    private static final String BASE_URL = "http://ms-clasificator:8081/api/public/internal";
    private static final String USER_ID = "665f1c2a9b1e8a3d4c5b6a71";
    private static final String URL = BASE_URL + "/exist-relation/" + USER_ID;
    private static final String SECRET = "secreto-de-prueba";

    private MsClasificatorClient service;
    private MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        service = new MsClasificatorClient(BASE_URL, SECRET);
        RestTemplate restTemplate = (RestTemplate) ReflectionTestUtils.getField(service, "restTemplate");
        server = MockRestServiceServer.bindTo(restTemplate).build();
    }

    @Nested
    @DisplayName("existRelation")
    class ExistRelation {

        @Test
        @DisplayName("C-3: llama a {clasificator.url}/exist-relation/{userId} con GET y la cabecera secretKey, y devuelve true")
        void conRelacion() {
            server.expect(requestTo(URL))
                    .andExpect(method(HttpMethod.GET))
                    .andExpect(header("secretKey", SECRET))
                    .andRespond(withSuccess("true", MediaType.APPLICATION_JSON));

            assertTrue(service.hasClinicalRelation(USER_ID));
            server.verify();
        }

        @Test
        @DisplayName("devuelve false si ms-clasificator responde false")
        void sinRelacion() {
            server.expect(requestTo(URL)).andRespond(withSuccess("false", MediaType.APPLICATION_JSON));

            assertFalse(service.hasClinicalRelation(USER_ID));
            server.verify();
        }

        @Test
        @DisplayName("B-1 corregido: si ms-clasificator responde con error lanza ExternalServiceException (503)")
        void errorDelServidor() {
            server.expect(requestTo(URL)).andRespond(withServerError());

            assertUnavailable("No fue posible verificar las relaciones clínicas del usuario. Intenta más tarde.", () -> service.hasClinicalRelation(USER_ID));
            server.verify();
        }

        @Test
        @DisplayName("B-1 corregido: un 404 (ruta mal configurada) tampoco se toma como \"sin relación\"")
        void rutaInexistente() {
            server.expect(requestTo(URL)).andRespond(withResourceNotFound());

            assertUnavailable("No fue posible verificar las relaciones clínicas del usuario. Intenta más tarde.", () -> service.hasClinicalRelation(USER_ID));
        }

        @Test
        @DisplayName("B-1 corregido: una respuesta sin cuerpo lanza ExternalServiceException")
        void sinCuerpo() {
            server.expect(requestTo(URL)).andRespond(withSuccess());

            assertUnavailable("No fue posible verificar las relaciones clínicas del usuario. Intenta más tarde.", () -> service.hasClinicalRelation(USER_ID));
        }

        @Test
        @DisplayName("B-1 corregido: si ms-clasificator no responde (red) lanza ExternalServiceException")
        void sinRed() {
            server.expect(requestTo(URL)).andRespond(request -> { throw new java.net.ConnectException("refused"); });

            assertUnavailable("No fue posible verificar las relaciones clínicas del usuario. Intenta más tarde.", () -> service.hasClinicalRelation(USER_ID));
        }
    }

    @Nested
    @DisplayName("register (ADR-016)")
    class Register {

        private static final String PATIENTS = BASE_URL + "/patients";
        private final PatientData patient = new PatientData("CC10203040", "2000-01-31", "F");

        @Test
        @DisplayName("POST {clasificator.url}/patients con secretKey y {userId, document, dob, sex}")
        void crea() {
            server.expect(requestTo(PATIENTS))
                    .andExpect(method(HttpMethod.POST))
                    .andExpect(header("secretKey", SECRET))
                    .andExpect(jsonPath("$.userId").value(USER_ID))
                    .andExpect(jsonPath("$.document").value("CC10203040"))
                    .andExpect(jsonPath("$.dob").value("2000-01-31"))
                    .andExpect(jsonPath("$.sex").value("F"))
                    .andRespond(withSuccess("{\"success\":true}", MediaType.APPLICATION_JSON));

            assertDoesNotThrow(() -> service.register(USER_ID, patient));
            server.verify();
        }

        @Test
        @DisplayName("un 400 con motivo responde 400 con ese mensaje; sin motivo legible, uno genérico")
        void rechazado() {
            server.expect(requestTo(PATIENTS)).andRespond(withBadRequest().contentType(MediaType.APPLICATION_JSON)
                    .body("{\"success\":false,\"message\":\"Ya existe un paciente con el documento: CC10203040\"}"));
            assertInvalidRequest("Ya existe un paciente con el documento: CC10203040", () -> service.register(USER_ID, patient));

            server.reset();
            server.expect(requestTo(PATIENTS)).andRespond(withBadRequest().body("<html>"));
            assertInvalidRequest("Los datos del paciente no son válidos", () -> service.register(USER_ID, patient));
        }

        @Test
        @DisplayName("un 401 (secreto mal configurado), un 500 o la falta de red responden 503")
        void noDisponible() {
            String message = "No fue posible completar el registro. Intenta más tarde.";
            server.expect(requestTo(PATIENTS)).andRespond(withUnauthorizedRequest());
            assertUnavailable(message, () -> service.register(USER_ID, patient));

            server.reset();
            server.expect(requestTo(PATIENTS)).andRespond(withServerError());
            assertUnavailable(message, () -> service.register(USER_ID, patient));

            server.reset();
            server.expect(requestTo(PATIENTS)).andRespond(request -> { throw new java.net.ConnectException("refused"); });
            assertUnavailable(message, () -> service.register(USER_ID, patient));
        }
    }
}
