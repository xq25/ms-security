package backend.ms_security.user.application.port.out;

import java.io.IOException;
import java.io.InputStream;

/**
 * Foto recibida, sin tipos de Spring Web (ADR-007). El contenido se abre solo al guardarlo.
 */
public record PhotoUpload(String originalFilename, String contentType, long size, Content content) {

    public boolean isEmpty() {
        return size == 0;
    }

    @FunctionalInterface
    public interface Content {
        InputStream open() throws IOException;
    }
}
