package backend.ms_security.shared.domain.exception;

/**
 * Base de las excepciones de dominio. El mensaje llega tal cual al cliente en ApiResponse.message,
 * así que debe ser apto para mostrarse; nunca debe incluir secretos (ADR-015).
 * La traducción a HTTP se hace en un solo lugar: shared.api.GlobalExceptionHandler.
 */
public abstract class DomainException extends RuntimeException {

    protected DomainException(String message) {
        super(message);
    }
}
