package backend.ms_security.user.application;

import backend.ms_security.shared.domain.exception.NotFoundException;
import backend.ms_security.user.domain.Profile;
import backend.ms_security.user.domain.User;
import backend.ms_security.user.application.port.out.ProfileRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ProfileService {

    private final ProfileRepository theProfileRepository;

    public ProfileService(ProfileRepository theProfileRepository) {
        this.theProfileRepository = theProfileRepository;
    }

    public List<Profile> find() {
        return this.theProfileRepository.findAll();
    }

    public Profile findById(String id) {
        Profile profile = this.theProfileRepository.findById(id).orElse(null);
        if (profile == null) throw new NotFoundException("Perfil no encontrado");
        return profile;
    }

    public Profile findProfileByUser(String user_id) {
        Profile profile = this.theProfileRepository.findByUserId(user_id).orElse(null);
        if (profile == null) throw new NotFoundException("Perfil no encontrado para ese usuario");
        return profile;
    }

    public Profile create(Profile newProfile) {
        return this.theProfileRepository.save(newProfile);
    }

    /** Perfil vacío ligado al usuario (registro y primer login OAuth). */
    public Profile createEmptyFor(User user) {
        Profile profile = new Profile();
        profile.setUser(user);
        return this.theProfileRepository.save(profile);
    }

    public Profile update(String id, Profile newProfile) {
        Profile actual = this.theProfileRepository.findById(id).orElse(null);
        if (actual == null) throw new NotFoundException("Perfil no encontrado");
        actual.setPhone(newProfile.getPhone());
        actual.setPhoto(newProfile.getPhoto());
        this.theProfileRepository.save(actual);
        return actual;
    }

    public void delete(String id) {
        Profile profile = this.theProfileRepository.findById(id).orElse(null);
        if (profile == null) throw new NotFoundException("Perfil no encontrado");
        this.theProfileRepository.delete(profile);
    }
}