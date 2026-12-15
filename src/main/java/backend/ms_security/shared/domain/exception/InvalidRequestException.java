package backend.ms_security.shared.domain.exception;

/** La petición no se puede atender con los datos recibidos → 400 (GlobalExceptionHandler). */
public class InvalidRequestException extends DomainException {

    public InvalidRequestException(String message) {
        super(message);
    }
}
