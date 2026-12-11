package backend.ms_security.auth.application;

import backend.ms_security.auth.application.port.out.SessionRepository;
import backend.ms_security.auth.application.port.out.TokenIssuer;
import backend.ms_security.auth.application.port.out.TokenVerifier;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.user.domain.User;
import org.springframework.stereotype.Component;

import java.util.Date;

/**
 * Crea la sesión de un usuario: token, sesión guardada y ligada al usuario, y releída de la base.
 * Antes esos pasos se repetían en register, login, OAuth y la sesión temporal de SecurityService.
 */
@Component
class SessionStarter {

    private final TokenIssuer tokenIssuer;
    private final TokenVerifier tokenVerifier;
    private final SessionRepository sessionRepository;

    SessionStarter(TokenIssuer tokenIssuer, TokenVerifier tokenVerifier, SessionRepository sessionRepository) {
        this.tokenIssuer = tokenIssuer;
        this.tokenVerifier = tokenVerifier;
        this.sessionRepository = sessionRepository;
    }

    /** Sesión activa con un token nuevo (registro y OAuth). BUG CONOCIDO S-3: sin 2FA. */
    Session startActive(User user) {
        return this.startWithToken(user, this.tokenIssuer.issue(user));
    }

    /** Sesión inactiva con un token nuevo, a la espera del código 2FA (login manual). */
    Session startPendingSecondFactor(User user, String code2FA) {
        String token = this.tokenIssuer.issue(user);
        return this.save(new Session(token, this.expirationOf(token), code2FA), user);
    }

    /** Sesión activa con un token ya emitido (enlace de recuperar contraseña). BUG CONOCIDO S-5. */
    Session startWithToken(User user, String token) {
        return this.save(new Session(token, this.expirationOf(token)), user);
    }

    /** Borra una sesión que no llegó a usarse (login cuyo código 2FA no se pudo enviar, ADR-007). */
    void discard(Session session) {
        this.sessionRepository.delete(session);
    }

    private Date expirationOf(String token) {
        return this.tokenVerifier.expirationOf(token).orElse(null);
    }

    private Session save(Session session, User user) {
        session.setUser(user);
        Session saved = this.sessionRepository.save(session);
        return this.sessionRepository.findById(saved.getId()).orElseThrow();
    }
}
