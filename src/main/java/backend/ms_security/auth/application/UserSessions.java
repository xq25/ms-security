package backend.ms_security.auth.application;

import backend.ms_security.auth.application.port.out.SessionRepository;
import backend.ms_security.auth.domain.Session;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.function.Predicate;

/**
 * Cierra sesiones de un usuario (ADR-025).
 * <ul>
 *   <li>Pedir o abrir un enlace de recuperación cierra solo las de recuperar contraseña: cualquiera puede pedir un
 *       enlace con un correo ajeno, así que no puede sacar a nadie de sus sesiones de login.</li>
 *   <li>Cambiar la contraseña cierra todas, menos la sesión de login desde la que se hizo el cambio.</li>
 * </ul>
 */
@Component
public class UserSessions {

    private final SessionRepository sessionRepository;

    public UserSessions(SessionRepository sessionRepository) {
        this.sessionRepository = sessionRepository;
    }

    /** Cierra las sesiones de recuperar contraseña activas del usuario. */
    public void closePasswordResetsOf(String userId) {
        this.close(userId, Session::isPasswordReset);
    }

    /**
     * Cierra todas las sesiones activas del usuario, de login y de recuperar contraseña, menos keepSessionId
     * (la sesión de login que hizo el cambio; null para no conservar ninguna).
     */
    public void closeAllExcept(String userId, String keepSessionId) {
        this.close(userId, session -> keepSessionId == null || !keepSessionId.equals(session.getId()));
    }

    private void close(String userId, Predicate<Session> which) {
        List<Session> sessions = this.sessionRepository.findByUserId(userId);
        if (sessions == null) return;
        sessions.stream()
                .filter(Session::isActive)
                .filter(which)
                .forEach(session -> {
                    session.setActive(false);
                    this.sessionRepository.save(session);
                });
    }
}
