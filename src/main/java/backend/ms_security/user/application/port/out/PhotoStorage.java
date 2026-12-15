package backend.ms_security.user.application.port.out;

import java.util.Optional;

/** Almacenamiento de fotos (ADR-007). El nombre de cada foto guarda quién la subió (ADR-021). */
public interface PhotoStorage {

    /** Guarda la foto a nombre de {@code ownerId} y devuelve su URL pública. */
    String store(PhotoUpload photo, String ownerId);

    void delete(String url);

    /** Quién subió la foto, si la URL es una foto guardada con dueño; vacío si es externa o anterior a ADR-021. */
    Optional<String> ownerOf(String url);

    /** Si la URL nombra una foto que existe en este almacenamiento (con dueño o anterior a ADR-021). */
    boolean isStored(String url);

    /** Borra todas las fotos subidas por {@code ownerId} (B-11) y devuelve cuántas borró. */
    int deleteOwnedBy(String ownerId);
}
