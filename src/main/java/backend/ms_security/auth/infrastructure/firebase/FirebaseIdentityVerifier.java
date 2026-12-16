package backend.ms_security.auth.infrastructure.firebase;

import backend.ms_security.auth.application.port.out.ExternalIdentity;
import backend.ms_security.auth.application.port.out.ExternalIdentityVerifier;
import backend.ms_security.shared.domain.exception.ExternalServiceException;
import com.google.firebase.auth.AuthErrorCode;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseToken;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** Verifica el idToken de Firebase que envía el front (ADR-007). */
@Component
public class FirebaseIdentityVerifier implements ExternalIdentityVerifier {

    private static final Logger log = LoggerFactory.getLogger(FirebaseIdentityVerifier.class);

    /**
     * Vacío si Firebase rechaza el token (inválido, vencido, revocado o ausente) o si no trae un correo verificado.
     *
     * @throws ExternalServiceException (503) si no se pueden obtener las claves públicas de Google o Firebase no
     *                                  está inicializado (ADR-007)
     */
    @Override
    public Optional<ExternalIdentity> verify(String idToken) {
        FirebaseToken token;
        try {
            token = FirebaseAuth.getInstance().verifyIdToken(idToken);
        } catch (FirebaseAuthException e) {
            if (e.getAuthErrorCode() == AuthErrorCode.CERTIFICATE_FETCH_FAILED) {
                log.warn("Firebase no disponible: no se pudieron obtener las claves públicas");
                throw unavailable();
            }
            log.warn("Token de Firebase rechazado: {}", e.getAuthErrorCode());
            return Optional.empty();
        } catch (IllegalArgumentException e) {
            log.warn("Token de Firebase vacío o mal formado");
            return Optional.empty();
        } catch (IllegalStateException e) {
            // FirebaseApp no inicializado (credenciales ausentes al arrancar).
            log.warn("Firebase no inicializado");
            throw unavailable();
        }
        return identityOf(token.getEmail(), token.isEmailVerified(), token.getName());
    }

    /**
     * Solo un correo que el proveedor verificó identifica al usuario (ADR-027): sin esta regla, una cuenta de Microsoft
     * de un directorio propio, con el correo de otra persona sin verificar, entraría como esa persona o registraría su
     * correo. Vacío si el token no trae correo o no está verificado.
     */
    static Optional<ExternalIdentity> identityOf(String email, boolean emailVerified, String name) {
        if (email == null || email.isBlank() || !emailVerified) {
            log.warn("Token de Firebase sin correo verificado");
            return Optional.empty();
        }
        return Optional.of(new ExternalIdentity(email, name));
    }

    private static ExternalServiceException unavailable() {
        return new ExternalServiceException("No fue posible verificar la identidad con el proveedor. Intenta más tarde.");
    }
}
