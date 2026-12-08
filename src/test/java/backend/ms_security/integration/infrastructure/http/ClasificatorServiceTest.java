package backend.ms_security.integration.infrastructure.http;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Contrato de la llamada saliente hacia ms-clasificator: GET {clasificator.url}/exist-relation/{userId}
 * (plan, 7.1; ADR-005, punto 3).
 */
class ClasificatorServiceTest {

    private static final String BASE_URL = "http://ms-clasificator:8081/api/public/internal";
    private static final String USER_ID = "665f1c2a9b1e8a3d4c5b6a71";
    private static final String URL = BASE_URL + "/exist-relation/" + USER_ID;

    private ClasificatorService service;
    private MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        service = new ClasificatorService();
        ReflectionTestUtils.setField(service, "clasificatorUrl", BASE_URL);
        RestTemplate restTemplate = (RestTemplate) ReflectionTestUtils.getField(service, "restTemplate");
        server = MockRestServiceServer.bindTo(restTemplate).build();
    }

    @Nested
    @DisplayName("existRelation")
    class ExistRelation {

        @Test
        @DisplayName("llama a {clasificator.url}/exist-relation/{userId} con GET, sin secretKey, y devuelve true")
        void conRelacion() {
            server.expect(requestTo(URL))
                    .andExpect(method(HttpMethod.GET))
                    .andRespond(withSuccess("true", MediaType.APPLICATION_JSON));

            assertTrue(service.existRelation(USER_ID));
            server.verify();
        }

        @Test
        @DisplayName("devuelve false si ms-clasificator responde false")
        void sinRelacion() {
            server.expect(requestTo(URL)).andRespond(withSuccess("false", MediaType.APPLICATION_JSON));

            assertFalse(service.existRelation(USER_ID));
            server.verify();
        }

        @Test
        @DisplayName("BUG CONOCIDO B-1: si ms-clasificator falla devuelve false (el usuario se puede borrar)")
        void falloDevuelveFalse() {
            server.expect(requestTo(URL)).andRespond(withServerError());

            assertFalse(service.existRelation(USER_ID));
            server.verify();
        }
    }
}
