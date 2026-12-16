package backend.ms_security.auth.application;

import backend.ms_security.auth.application.port.out.ExternalIdentity;
import backend.ms_security.auth.application.port.out.ExternalIdentityVerifier;
import backend.ms_security.auth.domain.PatientData;
import backend.ms_security.auth.domain.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Completar el registro de quien entró con un proveedor (ADR-027). */
@ExtendWith(MockitoExtension.class)
class RegisterOAuthTest {

    @Mock private ExternalIdentityVerifier identityVerifier;
    @Mock private RegisterUser registerUser;

    private RegisterOAuth registerOAuth;
    private final PatientData patient = new PatientData("CC10203040", "2000-01-31", "Female");

    @BeforeEach
    void setUp() {
        registerOAuth = new RegisterOAuth(identityVerifier, registerUser);
    }

    @Test
    @DisplayName("con token inválido o vencido no registra nada")
    void tokenInvalido() {
        when(identityVerifier.verify("malo")).thenReturn(Optional.empty());

        assertTrue(registerOAuth.register("malo", patient).isEmpty());
        verifyNoInteractions(registerUser);
    }

    @Test
    @DisplayName("verifica el token otra vez y registra con el correo del proveedor, no con uno del cliente")
    void registraConLaIdentidadVerificada() {
        ExternalIdentity identity = new ExternalIdentity("ana@test.local", "Ana");
        when(identityVerifier.verify("id-token")).thenReturn(Optional.of(identity));
        Session session = new Session("s-1");
        when(registerUser.registerExternal(identity, patient)).thenReturn(session);

        assertSame(session, registerOAuth.register("id-token", patient).orElseThrow());
    }
}
