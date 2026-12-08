package backend.ms_security.user.application;

import backend.ms_security.access.domain.UserRole;
import backend.ms_security.access.infrastructure.persistence.UserRoleRepository;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.auth.infrastructure.crypto.EncryptionService;
import backend.ms_security.auth.infrastructure.persistence.SessionRepository;
import backend.ms_security.integration.infrastructure.http.ClasificatorService;
import backend.ms_security.shared.api.ApiResponse;
import backend.ms_security.user.domain.Profile;
import backend.ms_security.user.domain.User;
import backend.ms_security.user.infrastructure.persistence.ProfileRepository;
import backend.ms_security.user.infrastructure.persistence.UserRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class UserService {

    private final UserRepository theUserRepository;
    private final ProfileRepository theProfileRepository;
    private final SessionRepository theSessionRepository;
    private final UserRoleRepository theUserRoleRepository;
    private final EncryptionService theEncryption;
    private final ClasificatorService clasificatorService;

    public UserService(UserRepository theUserRepository,
            ProfileRepository theProfileRepository,
            SessionRepository theSessionRepository,
            UserRoleRepository theUserRoleRepository,
            EncryptionService theEncryption,
            ClasificatorService clasificatorService) {
        this.theUserRepository = theUserRepository;
        this.theProfileRepository = theProfileRepository;
        this.theSessionRepository = theSessionRepository;
        this.theUserRoleRepository = theUserRoleRepository;
        this.theEncryption = theEncryption;
        this.clasificatorService = clasificatorService;
    }

    public ApiResponse<List<User>> find() {
        return ApiResponse.success(this.theUserRepository.findAll(), "Usuarios obtenidos correctamente");
    }

    public ApiResponse<User> findById(String id) {
        User theUser = this.theUserRepository.findById(id).orElse(null);
        if (theUser == null) return ApiResponse.error("Usuario no encontrado");
        return ApiResponse.success(theUser, "Usuario encontrado");
    }

    public ApiResponse<User> findByEmail(String email) {
        User theUser = this.theUserRepository.getUserByEmail(email);
        if (theUser == null) return ApiResponse.error("Usuario no encontrado");
        return ApiResponse.success(theUser, "Usuario encontrado");
    }

    public ApiResponse<User> create(User newUser) {
        newUser.setPassword(this.theEncryption.convertSHA256(newUser.getPassword()));
        return ApiResponse.success(this.theUserRepository.save(newUser), "Usuario creado correctamente");
    }

    public ApiResponse<User> update(String id, User newUser) {
        User actualUser = this.theUserRepository.findById(id).orElse(null);
        if (actualUser == null) return ApiResponse.error("Usuario no encontrado");
        actualUser.setName(newUser.getName());
        actualUser.setEmail(newUser.getEmail());
        actualUser.setPassword(this.theEncryption.convertSHA256(newUser.getPassword()));
        this.theUserRepository.save(actualUser);
        return ApiResponse.success(actualUser, "Usuario actualizado correctamente");
    }

    public ApiResponse<Void> delete(String id) {
        User theUser = this.theUserRepository.findById(id).orElse(null);
        if (theUser == null) return ApiResponse.error("Usuario no encontrado");
        if (this.clasificatorService.existRelation(theUser.getId())) {
            return ApiResponse.error("No se puede eliminar el usuario porque tiene un Doctor o Paciente asociado en el sistema");
        }
        Profile userProfile = this.theProfileRepository.findProfileByUserID(theUser.getId());
        if (userProfile != null) this.theProfileRepository.delete(userProfile);
        List<UserRole> roles = this.theUserRoleRepository.getRolesByUser(id);
        if (roles != null && !roles.isEmpty()) this.theUserRoleRepository.deleteAll(roles);
        this.theUserRepository.delete(theUser);
        return ApiResponse.success("Usuario eliminado correctamente");
    }

    public boolean existUserById(String user_id) {
        return this.theUserRepository.findById(user_id).orElse(null) != null;
    }

    public ApiResponse<Void> addProfile(String user_id, String profile_id) {
        User user = this.theUserRepository.findById(user_id).orElse(null);
        Profile profile = this.theProfileRepository.findById(profile_id).orElse(null);
        if (user == null || profile == null) return ApiResponse.error("Usuario o perfil no encontrado");
        profile.setUser(user);
        this.theProfileRepository.save(profile);
        return ApiResponse.success("Perfil asociado correctamente");
    }

    public ApiResponse<Void> removeProfile(String user_id, String profile_id) {
        User user = this.theUserRepository.findById(user_id).orElse(null);
        Profile profile = this.theProfileRepository.findById(profile_id).orElse(null);
        if (user == null || profile == null) return ApiResponse.error("Usuario o perfil no encontrado");
        profile.setUser(null);
        this.theProfileRepository.save(profile);
        return ApiResponse.success("Perfil desvinculado correctamente");
    }

    public ApiResponse<Void> addSession(String user_id, String session_id) {
        User theUser = this.theUserRepository.findById(user_id).orElse(null);
        Session theSession = this.theSessionRepository.findById(session_id).orElse(null);
        if (theUser == null || theSession == null) return ApiResponse.error("Usuario o sesión no encontrado");
        theSession.setUser(theUser);
        this.theSessionRepository.save(theSession);
        return ApiResponse.success("Sesión asociada correctamente");
    }

    public ApiResponse<Void> removeSession(String user_id, String session_id) {
        User theUser = this.theUserRepository.findById(user_id).orElse(null);
        Session theSession = this.theSessionRepository.findById(session_id).orElse(null);
        if (theUser == null || theSession == null) return ApiResponse.error("Usuario o sesión no encontrado");
        theSession.setUser(null);
        this.theSessionRepository.save(theSession);
        return ApiResponse.success("Sesión desvinculada correctamente");
    }
}