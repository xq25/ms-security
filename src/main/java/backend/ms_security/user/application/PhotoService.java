package backend.ms_security.user.application;

import backend.ms_security.access.application.OwnershipPolicy;
import backend.ms_security.shared.domain.exception.NotFoundException;
import backend.ms_security.user.application.port.out.PhotoStorage;
import backend.ms_security.user.application.port.out.PhotoUpload;
import backend.ms_security.user.application.port.out.ProfileRepository;
import backend.ms_security.user.domain.Profile;
import org.springframework.stereotype.Service;

@Service
public class PhotoService {

    private final PhotoStorage photoStorage;
    private final ProfileRepository profileRepository;
    private final OwnershipPolicy ownership;

    public PhotoService(PhotoStorage photoStorage, ProfileRepository profileRepository, OwnershipPolicy ownership) {
        this.photoStorage = photoStorage;
        this.profileRepository = profileRepository;
        this.ownership = ownership;
    }

    public String uploadPhoto(PhotoUpload photo) {
        validateFile(photo);
        return photoStorage.store(photo);
    }

    /**
     * Solo la foto del perfil propio, o cualquiera si es administrador (ADR-008, P-6). Una foto ajena responde
     * 404 "Foto no encontrada".
     */
    public void deletePhoto(String url) {
        if (url == null || url.isEmpty()) {
            return;
        }
        if (!this.ownership.isAdmin() && !this.isOwnPhoto(url)) {
            throw new NotFoundException("Foto no encontrada");
        }
        photoStorage.delete(url);
    }

    private boolean isOwnPhoto(String url) {
        return this.ownership.actorId()
                .flatMap(this.profileRepository::findByUserId)
                .map(Profile::getPhoto)
                .filter(url::equals)
                .isPresent();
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