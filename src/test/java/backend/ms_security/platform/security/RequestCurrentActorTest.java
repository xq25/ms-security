package backend.ms_security.platform.security;

import backend.ms_security.access.application.port.out.Actor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** El adaptador de CurrentActor lee lo que dejó el SecurityInterceptor (ADR-007, punto 3). */
class RequestCurrentActorTest {

    private final RequestCurrentActor currentActor = new RequestCurrentActor();

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    @DisplayName("devuelve el Actor de la petición en curso")
    void conActor() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        Actor actor = new Actor("u-1", List.of("Patient"));
        request.setAttribute(RequestCurrentActor.ATTRIBUTE, actor);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        assertEquals(actor, currentActor.get().orElseThrow());
    }

    @Test
    @DisplayName("vacío si la petición no pasó por el interceptor (rutas públicas)")
    void peticionSinActor() {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));

        assertTrue(currentActor.get().isEmpty());
    }

    @Test
    @DisplayName("vacío fuera de una petición")
    void sinPeticion() {
        assertTrue(currentActor.get().isEmpty());
    }
}
