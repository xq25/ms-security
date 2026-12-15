package backend.ms_security.auth.application;

import backend.ms_security.auth.application.port.out.CaptchaVerifier;
import backend.ms_security.auth.application.port.out.NotificationSender;
import backend.ms_security.auth.application.port.out.PasswordHasher;
import backend.ms_security.auth.application.port.out.SecondFactorCodeGenerator;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.shared.domain.exception.ExternalServiceException;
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

    /**
     * Contraseña fija que recibían los usuarios OAuth hasta la fase 5 (ADR-014, S-7). Las cuentas de la base actual
     * la conservan hasheada; se rechaza siempre, sin script de migración. Los usuarios OAuth nuevos no tienen contraseña.
     */
    static final String LEGACY_OAUTH_PASSWORD = "OAUTH_USER";

    private final CaptchaVerifier captchaVerifier;
    private final UserRepository userRepository;
    private final PasswordHasher passwordHasher;
    private final SecondFactorCodeGenerator codeGenerator;
    private final SessionStarter sessionStarter;
    private final NotificationSender notificationSender;
    /** Hash que se compara cuando el correo no existe (ver login). */
    private final String dummyHash;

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
        this.dummyHash = passwordHasher.hash("contrasena-de-relleno-para-igualar-tiempos");
    }

    /**
     * Migración en el login (ADR-012, punto 3): con la contraseña en claro ya verificada, guarda el hash nuevo si el
     * guardado es SHA-256 o tiene menos iteraciones. Si no se puede guardar, el login sigue: se reintenta la próxima vez.
     */
    private void rehashIfNeeded(User user, String password) {
        if (!this.passwordHasher.needsRehash(user.getPassword())) {
            return;
        }
        try {
            user.setPassword(this.passwordHasher.hash(password));
            this.userRepository.save(user);
        } catch (RuntimeException e) {
            log.warn("No se pudo actualizar el hash de la contraseña del usuario {}", user.getId(), e);
        }
    }

    /**
     * Vacío si el captcha, el correo o la contraseña no son válidos. Devuelve solo el id de la sesión pendiente.
     *
     * @throws ExternalServiceException (503) si reCAPTCHA no responde, o si el código no se pudo enviar; en ese caso
     *                                  la sesión pendiente se borra para que nadie pueda activarla (ADR-007)
     */
    public Optional<Session> login(String email, String password, String captchaToken) {
        if (!this.captchaVerifier.verify(captchaToken)) {
            log.warn("Captcha inválido o score bajo");
            return Optional.empty();
        }

        User user = this.userRepository.findByEmail(email).orElse(null);
        if (user == null || user.getPassword() == null || LEGACY_OAUTH_PASSWORD.equals(password)) {
            // Correo inexistente, usuario OAuth sin contraseña o la contraseña fija de los OAuth viejos (S-7): mismo
            // costo y misma respuesta que una contraseña incorrecta, así que nada revela si el correo existe.
            this.passwordHasher.matches(password, this.dummyHash);
            return Optional.empty();
        }
        if (!this.passwordHasher.matches(password, user.getPassword())) {
            return Optional.empty();
        }
        rehashIfNeeded(user, password);

        String code2FA = this.codeGenerator.generate();
        Session pending = this.sessionStarter.startPendingSecondFactor(user, code2FA);

        String body = "Hola " + user.getName() + ",\n\n"
                + "Tu código de autenticación de dos factores es: " + code2FA + "\n"
                + "⚠️ Este código expira en " + this.sessionStarter.secondFactorMinutes() + " minutos.\n\n"
                + "Si no solicitaste esto, ignora este mensaje.\n\n"
                + "El equipo de MS Security";
        try {
            this.notificationSender.send(user.getEmail(), body);
        } catch (ExternalServiceException e) {
            // Borrarla, no solo marcarla inactiva: una sesión pendiente ya está inactiva y VerifySecondFactor la
            // activaría con el código correcto, que se podría adivinar (S-4).
            this.sessionStarter.discard(pending);
            throw new ExternalServiceException("No fue posible enviar el código de verificación. Intenta más tarde.");
        }

        // Al cliente solo le llega el id: el token se entrega al verificar el código.
        return Optional.of(new Session(pending.getId()));
    }
}
