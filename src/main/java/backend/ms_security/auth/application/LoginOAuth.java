package backend.ms_security.auth.application;

import backend.ms_security.auth.application.port.out.ExternalIdentity;
import backend.ms_security.auth.application.port.out.ExternalIdentityVerifier;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.user.application.ProfileService;
import backend.ms_security.user.application.UserService;
import backend.ms_security.user.application.port.out.UserRepository;
import backend.ms_security.user.domain.User;
import org.springframework.stereotype.Service;

import java.util.Optional;

/** Login con Google, GitHub o Microsoft (Firebase). Los tres proveedores siguen el mismo flujo. */
@Service
public class LoginOAuth {

    // BUG CONOCIDO S-7: los usuarios OAuth quedan con esta contraseña y pueden entrar por el login manual.
    static final String OAUTH_PASSWORD = "OAUTH_USER";

    private final ExternalIdentityVerifier identityVerifier;
    private final UserRepository userRepository;
    private final UserService userService;
    private final ProfileService profileService;
    private final SessionStarter sessionStarter;

    public LoginOAuth(ExternalIdentityVerifier identityVerifier,
            UserRepository userRepository,
            UserService userService,
            ProfileService profileService,
            SessionStarter sessionStarter) {
        this.identityVerifier = identityVerifier;
        this.userRepository = userRepository;
        this.userService = userService;
        this.profileService = profileService;
        this.sessionStarter = sessionStarter;
    }

    /** Vacío si el proveedor no acepta el token. Si el usuario no existe, lo crea con un perfil vacío. */
    public Optional<Session> login(String idToken) {
        ExternalIdentity identity = this.identityVerifier.verify(idToken).orElse(null);
        if (identity == null) {
            return Optional.empty();
        }

        User user = this.userRepository.findByEmail(identity.email())
                .orElseGet(() -> this.createUser(identity));

        return Optional.of(this.sessionStarter.startActive(user));
    }

    private User createUser(ExternalIdentity identity) {
        User newUser = new User();
        newUser.setEmail(identity.email());
        newUser.setName(identity.name() != null ? identity.name() : identity.email());
        newUser.setPassword(OAUTH_PASSWORD);
        User created = this.userService.create(newUser);
        this.profileService.createEmptyFor(created);
        return created;
    }
}
