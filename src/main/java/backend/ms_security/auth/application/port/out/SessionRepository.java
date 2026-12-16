package backend.ms_security.auth.application.port.out;

import backend.ms_security.auth.domain.Session;

import java.util.Date;
import java.util.List;
import java.util.Optional;

/**
 * Puerto de persistencia de Session (ADR-006). Solo expone lo que usa la aplicación.
 */
public interface SessionRepository {

    List<Session> findAll();

    /** Sesiones abiertas en {@code now}: activas, sin vencer y que no son de recuperar contraseña. */
    long countOpenAt(Date now);

    /** Usuarios distintos con alguna sesión abierta en {@code now} (mismo criterio que {@link #countOpenAt}). */
    long countUsersWithOpenSessionAt(Date now);

    Optional<Session> findById(String id);

    /** true si ya se abrió una sesión con este enlace de recuperar contraseña (un solo uso, S-5). */
    boolean existsByResetTokenId(String resetTokenId);

    /** Las sesiones del usuario, activas o no (B-11). */
    List<Session> findByUserId(String userId);

    Session save(Session session);

    void delete(Session session);

    void deleteAll(List<Session> sessions);
}
