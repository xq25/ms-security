package backend.ms_security.support;

import backend.ms_security.shared.domain.exception.ConflictException;
import backend.ms_security.shared.domain.exception.ExternalServiceException;
import backend.ms_security.shared.domain.exception.InvalidRequestException;
import backend.ms_security.shared.domain.exception.NotFoundException;
import org.junit.jupiter.api.function.Executable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Comprueban la excepción de dominio y su mensaje, que llega tal cual al cliente (fase 2). */
public final class DomainAssertions {

    private DomainAssertions() {
    }

    public static void assertNotFound(String message, Executable call) {
        assertEquals(message, assertThrows(NotFoundException.class, call).getMessage());
    }

    public static void assertConflict(String message, Executable call) {
        assertEquals(message, assertThrows(ConflictException.class, call).getMessage());
    }

    public static void assertUnavailable(String message, Executable call) {
        assertEquals(message, assertThrows(ExternalServiceException.class, call).getMessage());
    }

    public static void assertInvalidRequest(String message, Executable call) {
        assertEquals(message, assertThrows(InvalidRequestException.class, call).getMessage());
    }
}
