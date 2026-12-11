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
import java.util.UUID;

/** Guarda las fotos en una carpeta local (volumen del contenedor) (ADR-007). */
@Component
public class LocalPhotoStorage implements PhotoStorage {

    // En tu application.properties defines: app.storage.location=uploads/photos
    private final String storageLocation;

    // En tu application.properties defines: app.base.url=http://localhost:8080
    private final String baseUrl;

    public LocalPhotoStorage(@Value("${app.storage.location}") String storageLocation,
            @Value("${app.base.url}") String baseUrl) {
        this.storageLocation = storageLocation;
        this.baseUrl = baseUrl;
    }

    @Override
    public String store(PhotoUpload photo) {
        try {
            // Generamos un nombre unico para evitar colisiones
            String filename = UUID.randomUUID() + "_" + photo.originalFilename();

            // Creamos la carpeta si no existe
            Path storagePath = Paths.get(storageLocation);
            if (!Files.exists(storagePath)) {
                Files.createDirectories(storagePath);
            }

            // Guardamos el archivo fisicamente
            Path destination = storagePath.resolve(filename);
            try (InputStream in = photo.content().open()) {
                Files.copy(in, destination);
            }

            // Retornamos la URL publica
            return baseUrl + "/photos/" + filename;

        } catch (IOException e) {
            throw new RuntimeException("Error al guardar la foto: " + e.getMessage());
        }
    }

    @Override
    public void delete(String url) {
        try {
            // Extraemos el nombre del archivo de la URL
            String filename = url.substring(url.lastIndexOf("/") + 1);
            Path filePath = Paths.get(storageLocation).resolve(filename);
            Files.deleteIfExists(filePath);
        } catch (IOException e) {
            throw new RuntimeException("Error al eliminar la foto: " + e.getMessage());
        }
    }
}