package backend.ms_security.shared.domain.exception;

/**
 * Un servicio externo no está disponible: red, timeout, error HTTP o respuesta ilegible → 503 (ADR-007).
 * No se usa cuando el servicio responde que no (captcha inválido, token rechazado): eso es 400 o 401.
 */
public class ExternalServiceException extends DomainException {

    public ExternalServiceException(String message) {
        super(message);
    }
}
