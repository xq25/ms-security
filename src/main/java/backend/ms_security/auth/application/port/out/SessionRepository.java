package backend.ms_security.auth.application.port.out;

import backend.ms_security.auth.domain.Session;

import java.util.List;
import java.util.Optional;

/**
 * Puerto de persistencia de Session (ADR-006). Solo expone lo que usa la aplicación.
 */
public interface SessionRepository {

    List<Session> findAll();

    Optional<Session> findById(String id);

    Optional<Session> findInvalidatedByToken(String token);

    Session save(Session session);

    void delete(Session session);
}
