package backend.ms_security.user.application;

import backend.ms_security.user.application.port.out.PhotoStorage;
import backend.ms_security.user.application.port.out.PhotoUpload;
import org.springframework.stereotype.Service;

@Service
public class PhotoService {

    private final PhotoStorage photoStorage;

    public PhotoService(PhotoStorage photoStorage) {
        this.photoStorage = photoStorage;
    }

    public String uploadPhoto(PhotoUpload photo) {
        validateFile(photo);
        return photoStorage.store(photo);
    }

    public void deletePhoto(String url) {
        if (url != null && !url.isEmpty()) {
            photoStorage.delete(url);
        }
    }

    private void validateFile(PhotoUpload file) {
        if (file == null || file.isEmpty()) {
            throw new RuntimeException("El archivo no puede estar vacio");
        }
        // Validamos que sea una imagen
        String contentType = file.contentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            throw new RuntimeException("Solo se permiten archivos de imagen");
        }
    }
}