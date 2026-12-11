package backend.ms_security.access.application.port.out;

import java.util.List;

/** Quién hace la petición: el usuario del token y los nombres de sus roles (ADR-007, punto 3). */
public record Actor(String userId, List<String> roleNames) {

    public Actor {
        roleNames = roleNames == null ? List.of() : List.copyOf(roleNames);
    }
}
