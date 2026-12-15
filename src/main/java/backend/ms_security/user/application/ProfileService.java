package backend.ms_security.user.application;

import backend.ms_security.access.application.OwnershipPolicy;
import backend.ms_security.shared.domain.exception.ConflictException;
import backend.ms_security.shared.domain.exception.InvalidRequestException;
import backend.ms_security.shared.domain.exception.NotFoundException;
import backend.ms_security.user.domain.Profile;
import backend.ms_security.user.domain.User;
import backend.ms_security.user.application.port.out.ProfileRepository;
import backend.ms_security.user.application.port.out.UserRepository;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Perfiles. Lectura, edición y borrado: solo el dueño o un administrador; listado: solo administradores.
 * Un perfil ajeno responde igual que uno inexistente (ADR-008, D-6).
 */
@Service
public class ProfileService {

    private final ProfileRepository theProfileRepository;
    private final UserRepository theUserRepository;
    private final OwnershipPolicy ownership;
    private final PhotoService photoService;

    public ProfileService(ProfileRepository theProfileRepository,
            UserRepository theUserRepository,
            OwnershipPolicy ownership,
            PhotoService photoService) {
        this.theProfileRepository = theProfileRepository;
        this.theUserRepository = theUserRepository;
        this.ownership = ownership;
        this.photoService = photoService;
    }

    /** Solo administradores (ADR-008). */
    public List<Profile> find() {
        if (!this.ownership.isAdmin()) throw new NotFoundException("Perfil no encontrado");
        return this.theProfileRepository.findAll();
    }

    public Profile findById(String id) {
        return this.theProfileRepository.findById(id)
                .filter(this::isAllowed)
                .orElseThrow(() -> new NotFoundException("Perfil no encontrado"));
    }

    public Profile findProfileByUser(String user_id) {
        if (!this.ownership.allows(user_id)) throw new NotFoundException("Perfil no encontrado para ese usuario");
        return this.theProfileRepository.findByUserId(user_id)
                .orElseThrow(() -> new NotFoundException("Perfil no encontrado para ese usuario"));
    }

    /**
     * Un administrador crea el perfil para el usuario del cuerpo; cualquier otro, solo el suyo: el usuario sale del
     * token y se ignora el del cuerpo (ADR-008, P-3). Un usuario tiene un solo perfil (ADR-020, B-8).
     *
     * @throws InvalidRequestException (400) si un administrador no indica el usuario
     * @throws NotFoundException (404) si el usuario no existe
     * @throws ConflictException (409) si el usuario ya tiene un perfil
     */
    public Profile create(Profile newProfile) {
        User owner = this.ownerFor(newProfile);
        if (this.theProfileRepository.findByUserId(owner.getId()).isPresent()) {
            throw new ConflictException("El usuario ya tiene un perfil");
        }
        newProfile.setUser(owner);
        return this.theProfileRepository.save(newProfile);
    }

    // El dueño del perfil nuevo: el del token, o el del cuerpo si quien crea es administrador (y debe existir).
    private User ownerFor(Profile newProfile) {
        if (!this.ownership.isAdmin()) {
            return this.ownership.actorId()
                    .flatMap(this.theUserRepository::findById)
                    .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));
        }
        User bodyUser = newProfile.getUser();
        if (bodyUser == null || bodyUser.getId() == null || bodyUser.getId().isBlank()) {
            throw new InvalidRequestException("El usuario del perfil es obligatorio");
        }
        return this.theUserRepository.findById(bodyUser.getId())
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));
    }

    /** Perfil vacío ligado al usuario (registro y primer login OAuth). */
    public Profile createEmptyFor(User user) {
        Profile profile = new Profile();
        profile.setUser(user);
        return this.theProfileRepository.save(profile);
    }

    /**
     * Cambia teléfono y foto. La foto debe ser del dueño del perfil, salvo que quien edita sea administrador
     * (ADR-021, P-7); la que deja de usar se borra del almacenamiento.
     *
     * @throws InvalidRequestException (400) si la foto es de otro usuario
     */
    public Profile update(String id, Profile newProfile) {
        Profile actual = this.findById(id);
        String ownerId = actual.getUser() == null ? null : actual.getUser().getId();
        String oldPhoto = actual.getPhoto();
        String newPhoto = newProfile.getPhoto();
        boolean changesPhoto = newPhoto != null && !newPhoto.isBlank() && !newPhoto.equals(oldPhoto);
        if (changesPhoto && !this.ownership.isAdmin() && !this.photoService.belongsTo(newPhoto, ownerId)) {
            throw new InvalidRequestException("La foto no pertenece a este usuario");
        }
        actual.setPhone(newProfile.getPhone());
        actual.setPhoto(newPhoto);
        this.theProfileRepository.save(actual);
        if (oldPhoto != null && !oldPhoto.equals(newPhoto)) {
            this.photoService.discardReplaced(oldPhoto, ownerId);
        }
        return actual;
    }

    /** Borra el perfil y su foto del almacenamiento, si no es de otro usuario (ADR-022). */
    public void delete(String id) {
        Profile profile = this.findById(id);
        this.theProfileRepository.delete(profile);
        this.photoService.discardReplaced(profile.getPhoto(), profile.getUser() == null ? null : profile.getUser().getId());
    }

    // Dueño del perfil o administrador. Un perfil sin usuario (DBRef roto) solo lo ve un administrador.
    private boolean isAllowed(Profile profile) {
        return this.ownership.allows(profile.getUser() == null ? null : profile.getUser().getId());
    }
}