package backend.ms_security.auth.application;

import backend.ms_security.auth.application.port.out.ExternalIdentity;
import backend.ms_security.auth.application.port.out.ExternalIdentityVerifier;
import backend.ms_security.user.application.port.out.UserRepository;
import backend.ms_security.user.domain.User;
import org.springframework.stereotype.Service;

/**
 * Login con Google, GitHub o Microsoft (Firebase). Los tres proveedores siguen el mismo flujo.
 * No crea usuarios (ADR-027): si el correo no está registrado, pide completar el registro de paciente con
 * {@link RegisterOAuth}, que crea todo o nada, igual que el registro público.
 */
@Service
public class LoginOAuth {

    private final ExternalIdentityVerifier identityVerifier;
    private final UserRepository userRepository;
    private final RegisterUser registerUser;
    private final SessionStarter sessionStarter;

    public LoginOAuth(ExternalIdentityVerifier identityVerifier,
            UserRepository userRepository,
            RegisterUser registerUser,
            SessionStarter sessionStarter) {
        this.identityVerifier = identityVerifier;
        this.userRepository = userRepository;
        this.registerUser = registerUser;
        this.sessionStarter = sessionStarter;
    }

    public OAuthLoginResult login(String idToken) {
        ExternalIdentity identity = this.identityVerifier.verify(idToken).orElse(null);
        if (identity == null) {
            return new OAuthLoginResult.Rejected();
        }
        User user = this.userRepository.findByEmail(identity.email()).orElse(null);
        if (user == null || this.registerUser.isPendingExternal(user)) {
            return new OAuthLoginResult.RegistrationRequired(identity.email(), RegisterUser.nameOf(identity));
        }
        return new OAuthLoginResult.SignedIn(this.sessionStarter.startActive(user));
    }
}
