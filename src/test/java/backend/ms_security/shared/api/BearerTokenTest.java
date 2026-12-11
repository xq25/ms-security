package backend.ms_security.shared.api;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class BearerTokenTest {

    private static MockHttpServletRequest withHeader(String value) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", value);
        return request;
    }

    @Test
    @DisplayName("devuelve el token sin el prefijo \"Bearer \"")
    void bearer() {
        assertEquals("abc.def.ghi", BearerToken.from(withHeader("Bearer abc.def.ghi")));
    }

    @Test
    @DisplayName("sin cabecera Authorization devuelve null")
    void sinCabecera() {
        assertNull(BearerToken.from(new MockHttpServletRequest()));
    }

    @Test
    @DisplayName("otro esquema (Basic) o sin espacio devuelve null")
    void otroEsquema() {
        assertNull(BearerToken.from(withHeader("Basic dXNlcjpwYXNz")));
        assertNull(BearerToken.from(withHeader("Bearerabc")));
    }
}
