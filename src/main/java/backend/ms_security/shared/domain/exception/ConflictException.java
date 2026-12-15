package backend.ms_security.shared.domain.exception;

/** La operación choca con el estado actual (duplicado, relación que lo impide). Se responde 409. */
public class ConflictException extends DomainException {

    public ConflictException(String message) {
        super(message);
    }
}
