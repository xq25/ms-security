package backend.ms_security.platform.security;

import backend.ms_security.access.application.port.out.Actor;
import backend.ms_security.access.application.port.out.CurrentActor;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.util.Optional;

/** Lee el Actor que el SecurityInterceptor dejó en la petición (ADR-007, punto 3). */
@Component
public class RequestCurrentActor implements CurrentActor {

    /** Nombre del atributo de la petición donde el interceptor guarda el Actor. */
    static final String ATTRIBUTE = RequestCurrentActor.class.getName() + ".actor";

    @Override
    public Optional<Actor> get() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(attributes.getAttribute(ATTRIBUTE, RequestAttributes.SCOPE_REQUEST))
                .filter(Actor.class::isInstance)
                .map(Actor.class::cast);
    }
}
