package backend.ms_security.auth.application;

import backend.ms_security.auth.application.port.out.ExternalIdentity;
import backend.ms_security.auth.application.port.out.ExternalIdentityVerifier;
import backend.ms_security.auth.domain.PatientData;
import backend.ms_security.auth.domain.Session;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Completa el registro de quien entró por primera vez con Google, GitHub o Microsoft (ADR-027): vuelve a verificar el
 * token del proveedor, así nadie registra un correo ajeno, y registra al usuario como paciente con las mismas reglas que
 * el registro público ({@link RegisterUser#registerExternal}).
 */
@Service
public class RegisterOAuth {

    private final ExternalIdentityVerifier identityVerifier;
    private final RegisterUser registerUser;

    public RegisterOAuth(ExternalIdentityVerifier identityVerifier, RegisterUser registerUser) {
        this.identityVerifier = identityVerifier;
        this.registerUser = registerUser;
    }

    /**
     * Vacío si el proveedor no acepta el token (inválido o vencido).
     * @throws backend.ms_security.shared.domain.exception.InvalidRequestException (400) y
     *         {@link backend.ms_security.shared.domain.exception.ExternalServiceException} (503): los de
     *         {@link RegisterUser#registerExternal}
     */
    public Optional<Session> register(String idToken, PatientData patient) {
        ExternalIdentity identity = this.identityVerifier.verify(idToken).orElse(null);
        if (identity == null) {
            return Optional.empty();
        }
        return Optional.of(this.registerUser.registerExternal(identity, patient));
    }
}
