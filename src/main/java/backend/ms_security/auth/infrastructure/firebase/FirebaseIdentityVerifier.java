package backend.ms_security.auth.infrastructure.firebase;

import backend.ms_security.auth.application.port.out.ExternalIdentity;
import backend.ms_security.auth.application.port.out.ExternalIdentityVerifier;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseToken;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** Verifica el idToken de Firebase que envía el front (ADR-007). */
@Component
public class FirebaseIdentityVerifier implements ExternalIdentityVerifier {

    private static final Logger log = LoggerFactory.getLogger(FirebaseIdentityVerifier.class);

    @Override
    public Optional<ExternalIdentity> verify(String idToken) {
        try {
            FirebaseToken token = FirebaseAuth.getInstance().verifyIdToken(idToken);
            return Optional.of(new ExternalIdentity(token.getEmail(), token.getName()));
        } catch (Exception e) {
            // Hoy no se distingue "token inválido" de "Firebase no responde" (ADR-007, rama fix posterior).
            log.warn("Error verificando el token de Firebase: {}", e.getMessage());
            return Optional.empty();
        }
    }
}
