package backend.ms_security.user.application;

import backend.ms_security.access.application.OwnershipPolicy;
import backend.ms_security.shared.domain.exception.InvalidRequestException;
import backend.ms_security.shared.domain.exception.NotFoundException;
import backend.ms_security.user.application.port.out.PhotoStorage;
import backend.ms_security.user.application.port.out.PhotoUpload;
import backend.ms_security.user.application.port.out.ProfileRepository;
import backend.ms_security.user.domain.Profile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Fotos de perfil. Cada foto se guarda a nombre de quien la sube (ADR-021): su dueño puede borrarla aunque no
 * esté en su perfil (B-10), y borrarla limpia el perfil que la usa (B-9).
 */
@Service
public class PhotoService {

    private static final Logger log = LoggerFactory.getLogger(PhotoService.class);

    private final PhotoStorage photoStorage;
    private final ProfileRepository profileRepository;
    private final OwnershipPolicy ownership;

    public PhotoService(PhotoStorage photoStorage, ProfileRepository profileRepository, OwnershipPolicy ownership) {
        this.photoStorage = photoStorage;
        this.profileRepository = profileRepository;
        this.ownership = ownership;
    }

    /** @throws InvalidRequestException (400) si el archivo está vacío o no es PNG, JPG, GIF o WEBP (B-5) */
    public String uploadPhoto(PhotoUpload photo) {
        validateFile(photo);
        String ownerId = this.ownership.actorId()
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));
        return photoStorage.store(photo, ownerId);
    }

    /**
     * Solo una foto propia, o cualquiera si es administrador (ADR-008, P-6). Propia: la subió el actor, o es la de
     * su perfil (fotos anteriores a ADR-021). Una foto ajena responde 404 "Foto no encontrada".
     * Los perfiles que la usaban quedan sin foto (B-9).
     */
    public void deletePhoto(String url) {
        if (url == null || url.isEmpty()) {
            return;
        }
        if (!this.ownership.isAdmin() && !this.isOwnPhoto(url)) {
            throw new NotFoundException("Foto no encontrada");
        }
        photoStorage.delete(url);
        for (Profile profile : this.profileRepository.findByPhoto(url)) {
            profile.setPhoto(null);
            this.profileRepository.save(profile);
        }
    }

    private boolean isOwnPhoto(String url) {
        return this.ownership.actorId()
                .filter(actor -> this.belongsTo(url, actor))
                .isPresent();
    }

    /** La subió {@code userId}, o es la foto actual de su perfil (fotos anteriores a ADR-021). */
    boolean belongsTo(String url, String userId) {
        if (userId == null) return false;
        if (this.photoStorage.ownerOf(url).filter(userId::equals).isPresent()) return true;
        return this.profileRepository.findByUserId(userId)
                .map(Profile::getPhoto)
                .filter(url::equals)
                .isPresent();
    }

    /**
     * Borra la foto que un perfil acaba de dejar (la cambió o la quitó), si está en el almacenamiento y no es de
     * otro usuario. Una URL externa nunca se borra. Si falla, solo queda en el log: el perfil ya se guardó.
     */
    void discardReplaced(String oldUrl, String ownerId) {
        if (oldUrl == null || oldUrl.isBlank() || !this.photoStorage.isStored(oldUrl)) return;
        if (this.photoStorage.ownerOf(oldUrl).filter(owner -> !owner.equals(ownerId)).isPresent()) return;
        try {
            this.photoStorage.delete(oldUrl);
        } catch (RuntimeException e) {
            log.warn("No se pudo borrar la foto reemplazada: {}", e.getClass().getSimpleName());
        }
    }

    /**
     * Borra del almacenamiento todas las fotos de un usuario que se va a borrar (B-11): las que subió y la de su
     * perfil si es anterior a ADR-021. Si falla, solo queda en el log: el usuario ya se borró.
     */
    void discardAllOf(String userId, String profilePhoto) {
        try {
            this.photoStorage.deleteOwnedBy(userId);
        } catch (RuntimeException e) {
            log.warn("No se pudieron borrar las fotos del usuario: {}", e.getClass().getSimpleName());
        }
        this.discardReplaced(profilePhoto, userId);
    }

    private void validateFile(PhotoUpload file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidRequestException("El archivo no puede estar vacio");
        }
        String contentType = file.contentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            throw new InvalidRequestException("Solo se permiten archivos de imagen");
        }
        if (file.extension().isEmpty()) {
            throw new InvalidRequestException("Solo se permiten imágenes PNG, JPG, GIF o WEBP");
        }
    }
}
