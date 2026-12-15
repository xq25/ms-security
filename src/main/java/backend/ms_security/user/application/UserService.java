package backend.ms_security.user.application;

import backend.ms_security.access.application.OwnershipPolicy;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.access.application.port.out.UserRoleRepository;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.auth.application.port.out.PasswordHasher;
import backend.ms_security.access.application.port.out.Actor;
import backend.ms_security.auth.application.UserSessions;
import backend.ms_security.auth.application.port.out.PasswordResetRepository;
import backend.ms_security.auth.application.port.out.SessionRepository;
import backend.ms_security.shared.domain.exception.ConflictException;
import backend.ms_security.shared.domain.exception.InvalidRequestException;
import backend.ms_security.shared.domain.exception.NotFoundException;
import backend.ms_security.user.application.port.out.ClinicalRelationChecker;
import backend.ms_security.user.domain.Email;
import backend.ms_security.user.domain.Profile;
import backend.ms_security.user.domain.User;
import backend.ms_security.user.application.port.out.ProfileRepository;
import backend.ms_security.user.application.port.out.UserRepository;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Usuarios. Lectura y edición por id o correo: solo el dueño o un administrador; listado: solo administradores.
 * Un usuario ajeno responde igual que uno inexistente (ADR-008, D-6).
 */
@Service
public class UserService {

    private final UserRepository theUserRepository;
    private final ProfileRepository theProfileRepository;
    private final SessionRepository theSessionRepository;
    private final PasswordResetRepository thePasswordResetRepository;
    private final UserSessions theUserSessions;
    private final UserRoleRepository theUserRoleRepository;
    private final PasswordHasher passwordHasher;
    private final ClinicalRelationChecker clinicalRelationChecker;
    private final OwnershipPolicy ownership;
    private final PhotoService photoService;

    public UserService(UserRepository theUserRepository,
            ProfileRepository theProfileRepository,
            SessionRepository theSessionRepository,
            PasswordResetRepository thePasswordResetRepository,
            UserSessions theUserSessions,
            UserRoleRepository theUserRoleRepository,
            PasswordHasher passwordHasher,
            ClinicalRelationChecker clinicalRelationChecker,
            OwnershipPolicy ownership,
            PhotoService photoService) {
        this.theUserRepository = theUserRepository;
        this.theProfileRepository = theProfileRepository;
        this.theSessionRepository = theSessionRepository;
        this.thePasswordResetRepository = thePasswordResetRepository;
        this.theUserSessions = theUserSessions;
        this.theUserRoleRepository = theUserRoleRepository;
        this.passwordHasher = passwordHasher;
        this.clinicalRelationChecker = clinicalRelationChecker;
        this.ownership = ownership;
        this.photoService = photoService;
    }

    /** Solo administradores (ADR-008). */
    public List<User> find() {
        if (!this.ownership.isAdmin()) throw new NotFoundException("Usuario no encontrado");
        return this.theUserRepository.findAll();
    }

    public User findById(String id) {
        return this.theUserRepository.findById(id)
                .filter(user -> this.ownership.allows(user.getId()))
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));
    }

    public User findByEmail(String email) {
        return this.theUserRepository.findByEmail(email)
                .filter(user -> this.ownership.allows(user.getId()))
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));
    }

    /**
     * @throws InvalidRequestException (400) si falta el correo o la contraseña (ADR-019)
     * @throws ConflictException (409) si el correo ya está registrado, con cualquier combinación de mayúsculas (ADR-018)
     */
    public User create(User newUser) {
        newUser.setEmail(this.availableEmail(newUser.getEmail(), null));
        if (newUser.getPassword() == null || newUser.getPassword().isBlank()) {
            throw new InvalidRequestException("La contraseña es obligatoria");
        }
        newUser.setPassword(this.passwordHasher.hash(newUser.getPassword()));
        return this.theUserRepository.save(newUser);
    }

    /**
     * Usuario de un proveedor externo (OAuth): sin contraseña, así que el login manual no le sirve (ADR-014, S-7).
     * Si quiere entrar con contraseña, usa "olvidé mi contraseña".
     */
    public User createWithoutPassword(User newUser) {
        newUser.setEmail(this.availableEmail(newUser.getEmail(), null));
        newUser.setPassword(null);
        return this.theUserRepository.save(newUser);
    }

    /**
     * Actualiza nombre y correo. Ignora la contraseña si llega: el front reenviaba el hash y guardar el perfil
     * cambiaba la contraseña (ADR-009, P-4). La contraseña se cambia con changePassword.
     *
     * @throws InvalidRequestException (400) si falta el correo: antes lo borraba y el usuario perdía el login (ADR-019)
     * @throws ConflictException (409) si el correo nuevo es de otro usuario (ADR-018, B-6)
     */
    public User update(String id, User newUser) {
        User actualUser = this.findById(id);
        String email = this.availableEmail(newUser.getEmail(), actualUser.getId());
        actualUser.setName(newUser.getName());
        actualUser.setEmail(email);
        this.theUserRepository.save(actualUser);
        return actualUser;
    }

    /**
     * Cambia la contraseña: dueño o administrador (ADR-008); un usuario ajeno responde 404. Se hashea una sola vez.
     * Cierra las demás sesiones del usuario (login y recuperar contraseña) y anula su enlace pendiente (ADR-014 S-5,
     * ADR-025).
     *
     * @throws InvalidRequestException (400) si la contraseña llega vacía
     */
    public void changePassword(String id, String newPassword) {
        User actualUser = this.findById(id);
        if (newPassword == null || newPassword.isBlank()) {
            throw new InvalidRequestException("La contraseña es obligatoria");
        }
        actualUser.setPassword(this.passwordHasher.hash(newPassword));
        this.theUserRepository.save(actualUser);
        // ADR-025: el enlace pendiente y todas las sesiones del usuario dejan de servir, menos la sesión de login desde
        // la que él mismo hizo el cambio. Una sesión de recuperar contraseña se cierra siempre (S-5); si el cambio lo
        // hace un administrador, se cierran todas las del usuario.
        this.thePasswordResetRepository.discard(id);
        String keep = this.ownership.actor()
                .filter(actor -> id.equals(actor.userId()) && !actor.isPasswordReset())
                .map(Actor::sessionId)
                .orElse(null);
        this.theUserSessions.closeAllExcept(id, keep);
    }

    /**
     * Exige el correo (ADR-019), lo normaliza y comprueba que no lo tenga otro usuario (ADR-018, B-6).
     *
     * @param ownerId el usuario que lo va a guardar; su propio correo no cuenta como repetido ({@code null} al crear)
     */
    private String availableEmail(String email, String ownerId) {
        if (email == null || email.isBlank()) {
            throw new InvalidRequestException("El correo es obligatorio");
        }
        String normalized = Email.normalize(email);
        this.theUserRepository.findByEmail(normalized)
                .filter(other -> !other.getId().equals(ownerId))
                .ifPresent(other -> {
                    throw new ConflictException("El correo ya está registrado");
                });
        return normalized;
    }

    /**
     * Borra el usuario con todo lo suyo: roles, perfil, sesiones (B-11), enlace de recuperación pendiente (ADR-025) y fotos (ADR-022). Antes comprueba que no
     * tenga relación clínica en ms-clasificator (409, o 503 si no responde: B-1).
     */
    public void delete(String id) {
        User theUser = this.theUserRepository.findById(id).orElse(null);
        if (theUser == null) throw new NotFoundException("Usuario no encontrado");
        if (this.clinicalRelationChecker.hasClinicalRelation(theUser.getId())) {
            throw new ConflictException("No se puede eliminar el usuario porque tiene un Doctor o Paciente asociado en el sistema");
        }
        List<UserRole> roles = this.theUserRoleRepository.findByUserId(id);
        if (roles != null && !roles.isEmpty()) this.theUserRoleRepository.deleteAll(roles);
        Profile userProfile = this.theProfileRepository.findByUserId(theUser.getId()).orElse(null);
        if (userProfile != null) this.theProfileRepository.delete(userProfile);
        // B-11: sus sesiones guardan su token y su código 2FA; sin usuario no sirven para nada (ADR-022).
        List<Session> sessions = this.theSessionRepository.findByUserId(id);
        if (sessions != null && !sessions.isEmpty()) this.theSessionRepository.deleteAll(sessions);
        this.thePasswordResetRepository.discard(id); // ADR-025
        this.theUserRepository.delete(theUser);
        this.photoService.discardAllOf(id, userProfile == null ? null : userProfile.getPhoto());
    }

    public boolean existUserById(String user_id) {
        return this.theUserRepository.findById(user_id).orElse(null) != null;
    }

    public void addProfile(String user_id, String profile_id) {
        User user = this.theUserRepository.findById(user_id).orElse(null);
        Profile profile = this.theProfileRepository.findById(profile_id).orElse(null);
        if (user == null || profile == null) throw new NotFoundException("Usuario o perfil no encontrado");
        // Un usuario tiene un solo perfil (ADR-020, B-8).
        this.theProfileRepository.findByUserId(user_id)
                .filter(other -> !other.getId().equals(profile_id))
                .ifPresent(other -> {
                    throw new ConflictException("El usuario ya tiene un perfil");
                });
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