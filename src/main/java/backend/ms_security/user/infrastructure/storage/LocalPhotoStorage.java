package backend.ms_security.user.infrastructure.storage;

import backend.ms_security.user.application.port.out.PhotoStorage;
import backend.ms_security.user.application.port.out.PhotoUpload;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Guarda las fotos en una carpeta local (volumen del contenedor) (ADR-007).
 * Nombre: {@code {idUsuario}_{uuid}.{extensión}}; el prefijo dice quién la subió (ADR-021). Las fotos anteriores
 * se llamaban {@code {uuid}_{nombre original}} y no tienen dueño en el nombre.
 */
@Component
public class LocalPhotoStorage implements PhotoStorage {

    private static final Pattern OWNED = Pattern.compile(
            "^([0-9a-f]{24})_[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(png|jpg|gif|webp)$");

    // app.storage.location, por ejemplo uploads/photos
    private final String storageLocation;

    // app.base.url, por ejemplo http://localhost:8080
    private final String baseUrl;

    public LocalPhotoStorage(@Value("${app.storage.location}") String storageLocation,
            @Value("${app.base.url}") String baseUrl) {
        this.storageLocation = storageLocation;
        this.baseUrl = baseUrl;
    }

    @Override
    public String store(PhotoUpload photo, String ownerId) {
        String extension = photo.extension()
                .orElseThrow(() -> new IllegalArgumentException("Formato de imagen no permitido"));
        if (ownerId == null || !ownerId.matches("[0-9a-f]{24}")) {
            throw new IllegalArgumentException("Dueño de la foto inválido");
        }
        try {
            String filename = ownerId + "_" + UUID.randomUUID() + "." + extension;

            Path storagePath = Paths.get(storageLocation);
            if (!Files.exists(storagePath)) {
                Files.createDirectories(storagePath);
            }

            Path destination = storagePath.resolve(filename);
            try (InputStream in = photo.content().open()) {
                Files.copy(in, destination);
            }

            return baseUrl + "/photos/" + filename;

        } catch (IOException e) {
            throw new RuntimeException("Error al guardar la foto: " + e.getMessage());
        }
    }

    @Override
    public void delete(String url) {
        try {
            String filename = url.substring(url.lastIndexOf("/") + 1);
            Path filePath = Paths.get(storageLocation).resolve(filename);
            Files.deleteIfExists(filePath);
        } catch (IOException e) {
            throw new RuntimeException("Error al eliminar la foto: " + e.getMessage());
        }
    }

    @Override
    public Optional<String> ownerOf(String url) {
        return filenameOf(url)
                .map(OWNED::matcher)
                .filter(Matcher::matches)
                .map(m -> m.group(1));
    }

    @Override
    public boolean isStored(String url) {
        return filenameOf(url).map(this::fileIn).filter(Files::isRegularFile).isPresent();
    }

    @Override
    public int deleteOwnedBy(String ownerId) {
        Path folder = Paths.get(storageLocation);
        if (ownerId == null || !Files.isDirectory(folder)) return 0;
        int deleted = 0;
        try (var files = Files.list(folder)) {
            for (Path file : files.toList()) {
                Matcher m = OWNED.matcher(file.getFileName().toString());
                if (m.matches() && m.group(1).equals(ownerId) && Files.deleteIfExists(file)) deleted++;
            }
        } catch (IOException e) {
            throw new RuntimeException("Error al eliminar las fotos: " + e.getMessage());
        }
        return deleted;
    }

    // El nombre del archivo, si la URL apunta a /photos/ y el nombre no sale de la carpeta.
    private static Optional<String> filenameOf(String url) {
        if (url == null) return Optional.empty();
        int slash = url.lastIndexOf('/');
        if (slash < 0 || !url.substring(0, slash + 1).endsWith("/photos/")) return Optional.empty();
        String filename = url.substring(slash + 1);
        if (filename.isEmpty() || filename.contains("..") || filename.contains("\\")) return Optional.empty();
        return Optional.of(filename);
    }

    private Path fileIn(String filename) {
        Path folder = Paths.get(storageLocation).toAbsolutePath().normalize();
        Path file = folder.resolve(filename).normalize();
        return file.startsWith(folder) ? file : folder;
    }
}
