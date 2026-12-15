package backend.ms_security.user.application.port.out;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.Optional;

/**
 * Foto recibida, sin tipos de Spring Web (ADR-007). El contenido se abre solo al guardarlo.
 */
public record PhotoUpload(String originalFilename, String contentType, long size, Content content) {

    // Formatos aceptados y la extensión con que se guardan (ADR-021). Fuera queda, por ejemplo, SVG, que puede
    // llevar scripts y se serviría desde nuestro dominio.
    private static final Map<String, String> EXTENSIONS = Map.of(
            "image/png", "png",
            "image/jpeg", "jpg",
            "image/gif", "gif",
            "image/webp", "webp");

    public boolean isEmpty() {
        return size == 0;
    }

    /** La extensión con que se guarda, o vacío si el tipo no es un formato aceptado. */
    public Optional<String> extension() {
        return Optional.ofNullable(contentType).map(type -> EXTENSIONS.get(type.toLowerCase()));
    }

    @FunctionalInterface
    public interface Content {
        InputStream open() throws IOException;
    }
}
