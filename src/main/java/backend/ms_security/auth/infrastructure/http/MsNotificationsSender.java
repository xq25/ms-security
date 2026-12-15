package backend.ms_security.auth.infrastructure.http;

import backend.ms_security.auth.application.port.out.NotificationSender;
import backend.ms_security.shared.domain.exception.ExternalServiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;

/** Envía correos con ms-notifications por HTTP (ADR-007). */
@Component
public class MsNotificationsSender implements NotificationSender {

    private static final Logger log = LoggerFactory.getLogger(MsNotificationsSender.class);

    private final String notificationsUrl;

    public MsNotificationsSender(@Value("${notifications.url}") String notificationsUrl) {
        this.notificationsUrl = notificationsUrl;
    }

    private final RestTemplate restTemplate = new RestTemplate();

    /**
     * Llama al microservicio de notificaciones para enviar un correo.
     * @param email      Destinatario
     * @param body       Cuerpo del mensaje
     * @throws ExternalServiceException si ms-notifications no responde o responde con error; cada caso de uso
     *                                  decide si eso hace fallar la operación (ADR-007)
     */
    @Override
    public void send(String email, String body) {
        try {
            Map<String, String> request = new HashMap<>();
            request.put("email", email);
            request.put("body", body);

            restTemplate.postForObject(
                    notificationsUrl + "/send-email",
                    request,
                    Map.class
            );

            log.info("Correo enviado a {}", maskEmail(email));

        } catch (RestClientException e) {
            // Solo el tipo de error: el mensaje puede traer la respuesta del servicio, que podría incluir el código 2FA (S-8).
            log.warn("Error al enviar correo a {}: {}", maskEmail(email), e.getClass().getSimpleName());
            throw new ExternalServiceException("No fue posible enviar el correo. Intenta más tarde.");
        }
    }

    /** Oculta el correo en los registros (S-8, ADR-015): "ana@test.local" -> "a***@test.local". */
    static String maskEmail(String email) {
        if (email == null) {
            return null;
        }
        int at = email.indexOf('@');
        if (at <= 0) {
            return "***";
        }
        return email.charAt(0) + "***" + email.substring(at);
    }
}
