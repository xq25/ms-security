package backend.ms_security.auth.application.port.out;

import java.util.Optional;

/** Verifica el token de un proveedor de identidad externo (ADR-007). */
public interface ExternalIdentityVerifier {

    /** Identidad del token; vacía si el proveedor no lo acepta o no responde. */
    Optional<ExternalIdentity> verify(String idToken);
}
