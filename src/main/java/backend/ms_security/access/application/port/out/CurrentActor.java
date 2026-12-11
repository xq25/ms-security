package backend.ms_security.access.application.port.out;

import java.util.Optional;

/**
 * El usuario de la petición en curso, resuelto una sola vez por el SecurityInterceptor (ADR-007, punto 3).
 * Vacío fuera de una petición protegida (rutas públicas, tareas internas).
 */
public interface CurrentActor {

    Optional<Actor> get();
}
