package backend.ms_security.auth.application;

import backend.ms_security.auth.application.port.out.SessionRepository;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.shared.domain.exception.UnauthorizedException;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Date;
import java.util.Optional;

/**
 * Activa la sesión pendiente del login si el código 2FA coincide (ADR-014, S-4): el código vence y admite un número
 * limitado de intentos. Vencido o agotado, la sesión pendiente se borra y hay que iniciar sesión de nuevo.
 */
@Service
public class VerifySecondFactor {

    /** Intentos fallidos que borran la sesión pendiente (ADR-014). */
    static final int MAX_FAILED_ATTEMPTS = 5;
    static final String EXPIRED = "El código 2FA expiró. Inicia sesión de nuevo.";
    static final String TOO_MANY_ATTEMPTS = "Demasiados intentos. Inicia sesión de nuevo.";

    private final SessionRepository sessionRepository;

    public VerifySecondFactor(SessionRepository sessionRepository) {
        this.sessionRepository = sessionRepository;
    }

    /**
     * La sesión activada, o vacío si no existe, no está pendiente de 2FA o el código no coincide (401 "Código 2FA
     * inválido"). Un código correcto sirve una sola vez: se borra de la sesión al activarla.
     *
     * @throws UnauthorizedException (401) si el código venció o se agotaron los intentos; la sesión pendiente se borra
     */
    public Optional<Session> verify(String code2FA, String sessionId) {
        Session session = sessionId == null ? null : this.sessionRepository.findById(sessionId).orElse(null);
        if (session == null || session.isActive() || session.getCode2FA() == null) {
            return Optional.empty();
        }

        // Sin vencimiento: sesión pendiente creada antes de la fase 5; se trata como vencida.
        Date codeExpiration = session.getCode2FAExpiration();
        if (codeExpiration == null || !codeExpiration.after(new Date())) {
            this.sessionRepository.delete(session);
            throw new UnauthorizedException(EXPIRED);
        }

        if (!sameCode(session.getCode2FA(), code2FA)) {
            int failed = session.getFailedAttempts() + 1;
            if (failed >= MAX_FAILED_ATTEMPTS) {
                this.sessionRepository.delete(session);
                throw new UnauthorizedException(TOO_MANY_ATTEMPTS);
            }
            session.setFailedAttempts(failed);
            this.sessionRepository.save(session);
            return Optional.empty();
        }

        session.setActive(true);
        session.setCode2FA(null);
        session.setCode2FAExpiration(null);
        session.setFailedAttempts(0);
        return Optional.of(this.sessionRepository.save(session));
    }

    // Tiempo constante: el tiempo de respuesta no revela cuántos dígitos coinciden.
    private static boolean sameCode(String expected, String received) {
        return received != null && MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                received.getBytes(StandardCharsets.UTF_8));
    }
}
