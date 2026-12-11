package backend.ms_security.user.application;

import backend.ms_security.access.application.OwnershipPolicy;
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

    public ProfileService(ProfileRepository theProfileRepository,
            UserRepository theUserRepository,
            OwnershipPolicy ownership) {
        this.theProfileRepository = theProfileRepository;
        this.theUserRepository = theUserRepository;
        this.ownership = ownership;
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
     * token y se ignora el del cuerpo (ADR-008, P-3).
     */
    public Profile create(Profile newProfile) {
        if (!this.ownership.isAdmin()) {
            User owner = this.ownership.actorId()
                    .flatMap(this.theUserRepository::findById)
                    .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));
            newProfile.setUser(owner);
        }
        return this.theProfileRepository.save(newProfile);
    }

    /** Perfil vacío ligado al usuario (registro y primer login OAuth). */
    public Profile createEmptyFor(User user) {
        Profile profile = new Profile();
        profile.setUser(user);
        return this.theProfileRepository.save(profile);
    }

    public Profile update(String id, Profile newProfile) {
        Profile actual = this.findById(id);
        actual.setPhone(newProfile.getPhone());
        actual.setPhoto(newProfile.getPhoto());
        this.theProfileRepository.save(actual);
        return actual;
    }

    public void delete(String id) {
        this.theProfileRepository.delete(this.findById(id));
    }

    // Dueño del perfil o administrador. Un perfil sin usuario (DBRef roto) solo lo ve un administrador.
    private boolean isAllowed(Profile profile) {
        return this.ownership.allows(profile.getUser() == null ? null : profile.getUser().getId());
    }
}