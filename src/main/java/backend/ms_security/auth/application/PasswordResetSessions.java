package backend.ms_security.auth.application;

import backend.ms_security.auth.application.port.out.SessionRepository;
import backend.ms_security.auth.domain.Session;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * ADR-025: un solo acceso de recuperación vigente. Cierra las sesiones de cambio de contraseña activas de un usuario
 * al abrir otro enlace, al pedir uno nuevo o al cambiar la contraseña. Las sesiones de login no se tocan.
 */
@Component
public class PasswordResetSessions {

    private final SessionRepository sessionRepository;

    public PasswordResetSessions(SessionRepository sessionRepository) {
        this.sessionRepository = sessionRepository;
    }

    public void closeAllOf(String userId) {
        List<Session> sessions = this.sessionRepository.findByUserId(userId);
        if (sessions == null) return;
        sessions.stream()
                .filter(session -> session.isPasswordReset() && session.isActive())
                .forEach(session -> {
                    session.setActive(false);
                    this.sessionRepository.save(session);
                });
    }
}
