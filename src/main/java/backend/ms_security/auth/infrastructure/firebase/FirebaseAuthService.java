package backend.ms_security.auth.infrastructure.firebase;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseToken;
import org.springframework.stereotype.Service;

@Service
public class FirebaseAuthService {

    private static final Logger log = LoggerFactory.getLogger(FirebaseAuthService.class);
    /**
     * Verifica el idToken que viene del frontend (Firebase)
     * y devuelve el token decodificado con la info del usuario.
     */
    public FirebaseToken verifyToken(String idToken) {
        try {
            return FirebaseAuth.getInstance().verifyIdToken(idToken);
        } catch (Exception e) {
            log.warn("Error verificando el token de Firebase: {}", e.getMessage());
            return null;
        }
    }
}
