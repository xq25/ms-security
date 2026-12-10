package backend.ms_security.user.application.port.out;

/** Almacenamiento de fotos (ADR-007). */
public interface PhotoStorage {

    /** Guarda la foto y devuelve su URL pública. */
    String store(PhotoUpload photo);

    void delete(String url);
}
