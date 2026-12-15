package backend.ms_security.auth.application;

import backend.ms_security.auth.application.port.out.NotificationSender;
import backend.ms_security.auth.application.port.out.SessionRepository;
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

import backend.ms_security.auth.application.port.out.PasswordResetRepository;
import backend.ms_security.auth.domain.PasswordReset;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

/**
 * Recuperar contraseña, en dos pasos: enviar el enlace con un token temporal y abrir una sesión con ese token.
 */
@Service
public class ResetPassword {

    private static final Logger log = LoggerFactory.getLogger(ResetPassword.class);

    // BUG CONOCIDO B-2: el enlace apunta siempre al front local.

    private final UserRepository userRepository;
    private final TokenIssuer tokenIssuer;
    private final TokenVerifier tokenVerifier;
    private final SessionRepository sessionRepository;
    private final SessionStarter sessionStarter;
    private final NotificationSender notificationSender;
    private final PasswordResetRepository passwordResetRepository;
    private final PasswordResetSessions passwordResetSessions;
    private final long resetTokenExpiration;
    // B-2: URL pública del front (app.front.url), sin la barra final
    private final String resetLink;

    public ResetPassword(UserRepository userRepository,
            TokenIssuer tokenIssuer,
            TokenVerifier tokenVerifier,
            SessionRepository sessionRepository,
            SessionStarter sessionStarter,
            NotificationSender notificationSender,
            PasswordResetRepository passwordResetRepository,
            PasswordResetSessions passwordResetSessions,
            @Value("${rest.expiration}") long resetTokenExpiration,
            @Value("${app.front.url:http://localhost:4200}") String frontUrl) {
        this.userRepository = userRepository;
        this.tokenIssuer = tokenIssuer;
        this.tokenVerifier = tokenVerifier;
        this.sessionRepository = sessionRepository;
        this.sessionStarter = sessionStarter;
        this.notificationSender = notificationSender;
        this.passwordResetRepository = passwordResetRepository;
        this.passwordResetSessions = passwordResetSessions;
        this.resetTokenExpiration = resetTokenExpiration;
        this.resetLink = frontUrl.trim().replaceAll("/+$", "") + "/reset-password?token=";
    }

    /**
     * Envía el enlace solo si el correo existe. El controlador responde lo mismo en ambos casos, y también si el envío
     * falla: un error distinto revelaría qué correos están registrados (ADR-007). El fallo solo queda en el log.
     * ADR-025: el enlace nuevo reemplaza al anterior; solo sirve el último que se envió. Las sesiones de cambio que ya
     * se habían abierto con enlaces anteriores se cierran.
     */
    public void request(String email) {
        this.userRepository.findByEmail(email).ifPresent(user -> {
            String resetId = UUID.randomUUID().toString();
            String resetToken = this.tokenIssuer.issuePasswordResetLink(user, resetId, this.resetTokenExpiration);
            this.passwordResetRepository.replace(new PasswordReset(user.getId(), resetId,
                    new Date(System.currentTimeMillis() + this.resetTokenExpiration)));
            this.passwordResetSessions.closeAllOf(user.getId());

            String body = "Hola " + user.getName() + ",\n\n"
                    + "Recibimos una solicitud para restablecer tu contraseña.\n"
                    + "Haz clic en el siguiente enlace para continuar:\n\n"
                    + this.resetLink + resetToken + "\n\n"
                    + "⚠️ Este enlace expira en 5 minutos.\n\n"
                    + "Si no solicitaste esto, ignora este mensaje.\n\n"
                    + "El equipo de MS Security";
            try {
                // Al correo guardado, no al escrito: la búsqueda ignora mayúsculas (ADR-018).
                this.notificationSender.send(user.getEmail(), body);
            } catch (ExternalServiceException e) {
                log.warn("No se pudo enviar el enlace de recuperación de contraseña");
            }
        });
    }

    /**
     * Convierte el enlace del correo en una sesión de recuperar contraseña (ADR-014, S-5): solo permite
     * PUT /api/users/{propio}/password, con un token propio. Vacío (401 "Token inválido o expirado") si el token no es
     * un enlace de recuperar contraseña válido, si el enlace ya se usó, si ya no es el vigente (se pidió otro o la
     * contraseña cambió: ADR-025) o si el usuario ya no existe.
     */
    public Optional<Session> openTemporalSession(String token) {
        String resetId = this.tokenVerifier.passwordResetIdFrom(token).orElse(null);
        User tokenUser = this.tokenVerifier.userFrom(token).orElse(null);
        if (resetId == null || tokenUser == null) {
            return Optional.empty();
        }

        if (this.sessionRepository.existsByResetTokenId(resetId)) {
            log.warn("Enlace de recuperación ya utilizado, acceso denegado");
            return Optional.empty();
        }

        // ADR-025: solo el último enlace enviado, y una vez; al usarlo deja de estar vigente.
        if (!this.passwordResetRepository.consume(tokenUser.getId(), resetId)) {
            log.warn("Enlace de recuperación que ya no es el vigente, acceso denegado");
            return Optional.empty();
        }

        User owner = this.userRepository.findById(tokenUser.getId()).orElse(null);
        if (owner == null) {
            return Optional.empty();
        }
        // ADR-025: la sesión nueva es la única de cambio de contraseña abierta del usuario
        this.passwordResetSessions.closeAllOf(owner.getId());
        return Optional.of(this.sessionStarter.startPasswordReset(owner, resetId, this.resetTokenExpiration));
    }
}
