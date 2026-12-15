package backend.ms_security.auth.application;

import backend.ms_security.auth.application.port.out.SessionRepository;
import backend.ms_security.auth.application.port.out.TokenIssuer;
import backend.ms_security.auth.application.port.out.TokenVerifier;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.user.domain.User;
import org.springframework.beans.factory.annotation.Value;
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
    /** Vigencia del código 2FA en milisegundos (ADR-014, S-4). */
    private final long secondFactorExpirationMs;

    SessionStarter(TokenIssuer tokenIssuer, TokenVerifier tokenVerifier, SessionRepository sessionRepository,
            @Value("${auth.second-factor.expiration-ms:300000}") long secondFactorExpirationMs) {
        this.tokenIssuer = tokenIssuer;
        this.tokenVerifier = tokenVerifier;
        this.sessionRepository = sessionRepository;
        this.secondFactorExpirationMs = secondFactorExpirationMs;
    }

    /** Minutos de vigencia del código 2FA, para el correo. */
    long secondFactorMinutes() {
        return this.secondFactorExpirationMs / 60_000;
    }

    /**
     * Sesión activa con un token nuevo (registro y OAuth). Sin 2FA: riesgo aceptado para el registro (ADR-014); el
     * login OAuth ya lo verificó el proveedor.
     */
    Session startActive(User user) {
        return this.startWithSessionToken(new Session(null, null), user);
    }

    /** Sesión inactiva con un token nuevo, a la espera del código 2FA (login manual). El código vence (S-4). */
    Session startPendingSecondFactor(User user, String code2FA) {
        Session pending = new Session(null, null, code2FA);
        pending.setCode2FAExpiration(new Date(System.currentTimeMillis() + this.secondFactorExpirationMs));
        return this.startWithSessionToken(pending, user);
    }

    /**
     * Guarda la sesión para obtener su id y después emite el token con ese id (sid), así el token se puede revocar
     * cerrando la sesión (ADR-014, S-3). Son dos escrituras.
     */
    private Session startWithSessionToken(Session session, User user) {
        session.setUser(user);
        Session saved = this.sessionRepository.save(session);
        String token = this.tokenIssuer.issue(user, saved.getId());
        saved.setToken(token);
        saved.setExpiration(this.expirationOf(token));
        return this.save(saved, user);
    }

    /**
     * Sesión de recuperar contraseña (ADR-014, S-5): activa, con alcance password-reset, el id del enlace que la abrió
     * (para que el enlace sea de un solo uso) y un token propio con su sid, que vence en expirationMs. La autorización
     * solo le deja cambiar la contraseña del propio usuario.
     */
    Session startPasswordReset(User user, String resetTokenId, long expirationMs) {
        Session session = new Session(null, null);
        session.setScope(Session.PASSWORD_RESET_SCOPE);
        session.setResetTokenId(resetTokenId);
        session.setUser(user);
        Session saved = this.sessionRepository.save(session);
        String token = this.tokenIssuer.issue(user, saved.getId(), expirationMs);
        saved.setToken(token);
        saved.setExpiration(this.expirationOf(token));
        return this.save(saved, user);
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
