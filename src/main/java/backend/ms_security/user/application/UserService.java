package backend.ms_security.user.application;

import backend.ms_security.access.domain.UserRole;
import backend.ms_security.access.application.port.out.UserRoleRepository;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.auth.application.port.out.PasswordHasher;
import backend.ms_security.auth.application.port.out.SessionRepository;
import backend.ms_security.shared.domain.exception.ConflictException;
import backend.ms_security.shared.domain.exception.NotFoundException;
import backend.ms_security.user.application.port.out.ClinicalRelationChecker;
import backend.ms_security.user.domain.Profile;
import backend.ms_security.user.domain.User;
import backend.ms_security.user.application.port.out.ProfileRepository;
import backend.ms_security.user.application.port.out.UserRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class UserService {

    private final UserRepository theUserRepository;
    private final ProfileRepository theProfileRepository;
    private final SessionRepository theSessionRepository;
    private final UserRoleRepository theUserRoleRepository;
    private final PasswordHasher passwordHasher;
    private final ClinicalRelationChecker clinicalRelationChecker;

    public UserService(UserRepository theUserRepository,
            ProfileRepository theProfileRepository,
            SessionRepository theSessionRepository,
            UserRoleRepository theUserRoleRepository,
            PasswordHasher passwordHasher,
            ClinicalRelationChecker clinicalRelationChecker) {
        this.theUserRepository = theUserRepository;
        this.theProfileRepository = theProfileRepository;
        this.theSessionRepository = theSessionRepository;
        this.theUserRoleRepository = theUserRoleRepository;
        this.passwordHasher = passwordHasher;
        this.clinicalRelationChecker = clinicalRelationChecker;
    }

    public List<User> find() {
        return this.theUserRepository.findAll();
    }

    public User findById(String id) {
        User theUser = this.theUserRepository.findById(id).orElse(null);
        if (theUser == null) throw new NotFoundException("Usuario no encontrado");
        return theUser;
    }

    public User findByEmail(String email) {
        User theUser = this.theUserRepository.findByEmail(email).orElse(null);
        if (theUser == null) throw new NotFoundException("Usuario no encontrado");
        return theUser;
    }

    public User create(User newUser) {
        newUser.setPassword(this.passwordHasher.hash(newUser.getPassword()));
        return this.theUserRepository.save(newUser);
    }

    public User update(String id, User newUser) {
        User actualUser = this.theUserRepository.findById(id).orElse(null);
        if (actualUser == null) throw new NotFoundException("Usuario no encontrado");
        actualUser.setName(newUser.getName());
        actualUser.setEmail(newUser.getEmail());
        actualUser.setPassword(this.passwordHasher.hash(newUser.getPassword()));
        this.theUserRepository.save(actualUser);
        return actualUser;
    }

    public void delete(String id) {
        User theUser = this.theUserRepository.findById(id).orElse(null);
        if (theUser == null) throw new NotFoundException("Usuario no encontrado");
        if (this.clinicalRelationChecker.hasClinicalRelation(theUser.getId())) {
            throw new ConflictException("No se puede eliminar el usuario porque tiene un Doctor o Paciente asociado en el sistema");
        }
        Profile userProfile = this.theProfileRepository.findByUserId(theUser.getId()).orElse(null);
        if (userProfile != null) this.theProfileRepository.delete(userProfile);
        List<UserRole> roles = this.theUserRoleRepository.findByUserId(id);
        if (roles != null && !roles.isEmpty()) this.theUserRoleRepository.deleteAll(roles);
        this.theUserRepository.delete(theUser);
    }

    public boolean existUserById(String user_id) {
        return this.theUserRepository.findById(user_id).orElse(null) != null;
    }

    public void addProfile(String user_id, String profile_id) {
        User user = this.theUserRepository.findById(user_id).orElse(null);
        Profile profile = this.theProfileRepository.findById(profile_id).orElse(null);
        if (user == null || profile == null) throw new NotFoundException("Usuario o perfil no encontrado");
        profile.setUser(user);
        this.theProfileRepository.save(profile);
    }

    public void removeProfile(String user_id, String profile_id) {
        User user = this.theUserRepository.findById(user_id).orElse(null);
        Profile profile = this.theProfileRepository.findById(profile_id).orElse(null);
        if (user == null || profile == null) throw new NotFoundException("Usuario o perfil no encontrado");
        profile.setUser(null);
        this.theProfileRepository.save(profile);
    }

    public void addSession(String user_id, String session_id) {
        User theUser = this.theUserRepository.findById(user_id).orElse(null);
        Session theSession = this.theSessionRepository.findById(session_id).orElse(null);
        if (theUser == null || theSession == null) throw new NotFoundException("Usuario o sesión no encontrado");
        theSession.setUser(theUser);
        this.theSessionRepository.save(theSession);
    }

    public void removeSession(String user_id, String session_id) {
        User theUser = this.theUserRepository.findById(user_id).orElse(null);
        Session theSession = this.theSessionRepository.findById(session_id).orElse(null);
        if (theUser == null || theSession == null) throw new NotFoundException("Usuario o sesión no encontrado");
        theSession.setUser(null);
        this.theSessionRepository.save(theSession);
    }
}