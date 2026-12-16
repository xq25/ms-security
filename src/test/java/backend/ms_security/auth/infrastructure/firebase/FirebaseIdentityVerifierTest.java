package backend.ms_security.auth.infrastructure.firebase;

import backend.ms_security.auth.application.port.out.ExternalIdentity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Regla del correo verificado (ADR-027). La verificación de la firma la hace el SDK de Firebase. */
class FirebaseIdentityVerifierTest {

    @Test
    @DisplayName("ADR-027: un correo verificado por el proveedor identifica al usuario")
    void correoVerificado() {
        ExternalIdentity identity = FirebaseIdentityVerifier.identityOf("ana@test.local", true, "Ana").orElseThrow();

        assertEquals("ana@test.local", identity.email());
        assertEquals("Ana", identity.name());
    }

    @Test
    @DisplayName("ADR-027: un correo sin verificar no identifica a nadie (cuentas con el correo de otra persona)")
    void correoSinVerificar() {
        assertTrue(FirebaseIdentityVerifier.identityOf("ana@test.local", false, "Ana").isEmpty());
    }

    @Test
    @DisplayName("ADR-027: un token sin correo no identifica a nadie")
    void sinCorreo() {
        assertTrue(FirebaseIdentityVerifier.identityOf(null, true, "Ana").isEmpty());
        assertTrue(FirebaseIdentityVerifier.identityOf(" ", true, "Ana").isEmpty());
    }
}
