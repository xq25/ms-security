package backend.ms_security.auth.application.port.out;

/** Envío de correos a través de ms-notifications (ADR-007). */
public interface NotificationSender {

    void send(String email, String body);
}
