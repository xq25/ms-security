package backend.ms_security.auth.application;

import backend.ms_security.auth.application.port.out.NotificationSender;
import backend.ms_security.auth.application.port.out.TokenIssuer;
import backend.ms_security.auth.application.port.out.TokenVerifier;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.shared.domain.exception.ExternalServiceException;
import backend.ms_security.user.application.port.out.UserRepository;
import backend.ms_security.user.domain.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Recuperar contraseña, en dos pasos: enviar el enlace con un token temporal y abrir una sesión con ese token.
 */
@Service
public class ResetPassword {

    private static final Logger log = LoggerFactory.getLogger(ResetPassword.class);

    // BUG CONOCIDO B-2: el enlace apunta siempre al front local.
    private static final String RESET_LINK = "http://localhost:4200/reset-password?token=";

    private final UserRepository userRepository;
    private final TokenIssuer tokenIssuer;
    private final TokenVerifier tokenVerifier;
    private final SessionService sessionService;
    private final SessionStarter sessionStarter;
    private final NotificationSender notificationSender;
    private final long resetTokenExpiration;

    public ResetPassword(UserRepository userRepository,
            TokenIssuer tokenIssuer,
            TokenVerifier tokenVerifier,
            SessionService sessionService,
            SessionStarter sessionStarter,
            NotificationSender notificationSender,
            @Value("${rest.expiration}") long resetTokenExpiration) {
        this.userRepository = userRepository;
        this.tokenIssuer = tokenIssuer;
        this.tokenVerifier = tokenVerifier;
        this.sessionService = sessionService;
        this.sessionStarter = sessionStarter;
        this.notificationSender = notificationSender;
        this.resetTokenExpiration = resetTokenExpiration;
    }

    /**
     * Envía el enlace solo si el correo existe. El controlador responde lo mismo en ambos casos, y también si el envío
     * falla: un error distinto revelaría qué correos están registrados (ADR-007). El fallo solo queda en el log.
     */
    public void request(String email) {
        this.userRepository.findByEmail(email).ifPresent(user -> {
            String resetToken = this.tokenIssuer.issueTemporal(user, this.resetTokenExpiration);

            String body = "Hola " + user.getName() + ",\n\n"
                    + "Recibimos una solicitud para restablecer tu contraseña.\n"
                    + "Haz clic en el siguiente enlace para continuar:\n\n"
                    + RESET_LINK + resetToken + "\n\n"
                    + "⚠️ Este enlace expira en 5 minutos.\n\n"
                    + "Si no solicitaste esto, ignora este mensaje.\n\n"
                    + "El equipo de MS Security";
            try {
                this.notificationSender.send(email, body);
            } catch (ExternalServiceException e) {
                log.warn("No se pudo enviar el enlace de recuperación de contraseña");
            }
        });
    }

    /**
     * Convierte el token del enlace en una sesión. Vacío si el token es inválido o ya está en una sesión cerrada.
     * BUG CONOCIDO S-5: la sesión es completa y activa, con todos los roles del usuario.
     */
    public Optional<Session> openTemporalSession(String token) {
        User tokenUser = this.tokenVerifier.userFrom(token).orElse(null);
        if (tokenUser == null) {
            return Optional.empty();
        }

        if (this.sessionService.isTokenAlreadyUsed(token)) {
            log.warn("Token ya utilizado, acceso denegado");
            return Optional.empty();
        }

        // Como antes: si el usuario ya no existe, la sesión queda sin usuario.
        User owner = this.userRepository.findById(tokenUser.getId()).orElse(null);
        return Optional.of(this.sessionStarter.startWithToken(owner, token));
    }
}
