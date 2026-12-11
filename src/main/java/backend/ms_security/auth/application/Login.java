package backend.ms_security.auth.application;

import backend.ms_security.auth.application.port.out.CaptchaVerifier;
import backend.ms_security.auth.application.port.out.NotificationSender;
import backend.ms_security.auth.application.port.out.PasswordHasher;
import backend.ms_security.auth.application.port.out.SecondFactorCodeGenerator;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.user.application.port.out.UserRepository;
import backend.ms_security.user.domain.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Optional;

/** Login manual: captcha, contraseña y envío del código 2FA. La sesión queda inactiva hasta verificar el código. */
@Service
public class Login {

    private static final Logger log = LoggerFactory.getLogger(Login.class);

    private final CaptchaVerifier captchaVerifier;
    private final UserRepository userRepository;
    private final PasswordHasher passwordHasher;
    private final SecondFactorCodeGenerator codeGenerator;
    private final SessionStarter sessionStarter;
    private final NotificationSender notificationSender;

    public Login(CaptchaVerifier captchaVerifier,
            UserRepository userRepository,
            PasswordHasher passwordHasher,
            SecondFactorCodeGenerator codeGenerator,
            SessionStarter sessionStarter,
            NotificationSender notificationSender) {
        this.captchaVerifier = captchaVerifier;
        this.userRepository = userRepository;
        this.passwordHasher = passwordHasher;
        this.codeGenerator = codeGenerator;
        this.sessionStarter = sessionStarter;
        this.notificationSender = notificationSender;
    }

    /** Vacío si el captcha, el correo o la contraseña no son válidos. Devuelve solo el id de la sesión pendiente. */
    public Optional<Session> login(String email, String password, String captchaToken) {
        if (!this.captchaVerifier.verify(captchaToken)) {
            log.warn("Captcha inválido o score bajo");
            return Optional.empty();
        }

        User user = this.userRepository.findByEmail(email).orElse(null);
        if (user == null || !this.passwordHasher.matches(password, user.getPassword())) {
            return Optional.empty();
        }

        String code2FA = this.codeGenerator.generate();
        Session pending = this.sessionStarter.startPendingSecondFactor(user, code2FA);

        String body = "Hola " + user.getName() + ",\n\n"
                + "Tu código de autenticación de dos factores es: " + code2FA + "\n"
                + "⚠️ Este código expira en 5 minutos.\n\n"
                + "Si no solicitaste esto, ignora este mensaje.\n\n"
                + "El equipo de MS Security";
        this.notificationSender.send(user.getEmail(), body);

        // Al cliente solo le llega el id: el token se entrega al verificar el código.
        return Optional.of(new Session(pending.getId()));
    }
}
