package backend.ms_security.shared.domain.exception;

/** El recurso pedido no existe. Se responde 404. */
public class NotFoundException extends DomainException {

    public NotFoundException(String message) {
        super(message);
    }
}
