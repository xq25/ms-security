package backend.ms_security.shared.domain.exception;

/** Credenciales o código rechazados, con un mensaje que el cliente debe mostrar → 401 (GlobalExceptionHandler). */
public class UnauthorizedException extends DomainException {

    public UnauthorizedException(String message) {
        super(message);
    }
}
