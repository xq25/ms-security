package backend.ms_security.auth.application;

import backend.ms_security.access.application.UserRoleService;
import backend.ms_security.access.application.DefaultRoles;
import backend.ms_security.access.domain.Role;
import backend.ms_security.auth.application.port.out.ExternalIdentity;
import backend.ms_security.auth.application.port.out.NotificationSender;
import backend.ms_security.auth.domain.Session;
import java.util.List;
import backend.ms_security.auth.domain.PatientData;
import backend.ms_security.auth.application.port.out.PatientRegistrar;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.access.application.port.out.UserRoleRepository;
import backend.ms_security.shared.domain.exception.DomainException;
import backend.ms_security.shared.domain.exception.ExternalServiceException;
import backend.ms_security.shared.domain.exception.InvalidRequestException;
import backend.ms_security.user.application.ProfileService;
import backend.ms_security.user.application.UserService;
import backend.ms_security.user.application.port.out.UserRepository;
import backend.ms_security.user.domain.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Registro público y por OAuth (ADR-027): usuario, rol por defecto, paciente en ms-clasificator (ADR-016), perfil vacío, sesión y correo de
 * bienvenida. Si el paciente no se puede crear, se deshace el usuario: no quedan registros a medias.
 */
@Service
public class RegisterUser {

    private static final Logger log = LoggerFactory.getLogger(RegisterUser.class);

    private final UserRepository userRepository;
    private final DefaultRoles defaultRoles;
    private final UserService userService;
    private final UserRoleService userRoleService;
    private final ProfileService profileService;
    private final SessionStarter sessionStarter;
    private final NotificationSender notificationSender;
    private final PatientRegistrar patientRegistrar;
    private final UserRoleRepository userRoleRepository;

    // Rol que recibe todo usuario registrado por la ruta pública: lo decide el servidor, nunca el cliente (ADR-014, S-1).

    public RegisterUser(UserRepository userRepository,
            DefaultRoles defaultRoles,
            UserService userService,
            UserRoleService userRoleService,
            ProfileService profileService,
            SessionStarter sessionStarter,
            NotificationSender notificationSender,
            PatientRegistrar patientRegistrar,
            UserRoleRepository userRoleRepository) {
        this.userRepository = userRepository;
        this.defaultRoles = defaultRoles;
        this.userService = userService;
        this.userRoleService = userRoleService;
        this.profileService = profileService;
        this.sessionStarter = sessionStarter;
        this.notificationSender = notificationSender;
        this.patientRegistrar = patientRegistrar;
        this.userRoleRepository = userRoleRepository;
    }

    /**
     * @throws InvalidRequestException (400) si faltan los datos del usuario, su correo o su contraseña (ADR-019),
     *         si faltan los datos del paciente, si falta el rol por defecto, el correo ya existe, no se pudo asignar el
     *         rol o ms-clasificator rechaza el paciente (con su motivo)
     * @throws ExternalServiceException (503) si ms-clasificator no responde. En los dos últimos casos el usuario se borra.
     */
    public Session register(User newUser, PatientData patient) {
        if (newUser == null) {
            throw new InvalidRequestException("Faltan los datos del usuario");
        }
        if (patient == null) {
            throw new InvalidRequestException("Faltan los datos del paciente");
        }
        boolean emailTaken = this.userRepository.findByEmail(newUser.getEmail()).isPresent();
        Role patientRole = this.patientRole();
        if (emailTaken) {
            throw new InvalidRequestException("El correo ya está registrado");
        }
        User user = this.userService.create(newUser);
        return this.completeAsPatient(user, patientRole, patient, true);
    }

    /**
     * Registro de quien entró con Google, GitHub o Microsoft (ADR-027): el usuario queda sin contraseña, con el nombre y
     * el correo del proveedor, y por lo demás igual que {@link #register}. Si el correo es de un usuario de OAuth que nunca
     * completó su registro ({@link #isPendingExternal}), lo completa sobre ese usuario en lugar de crear otro.
     *
     * @throws InvalidRequestException (400) si faltan los datos del paciente, falta el rol por defecto, el correo ya está
     *         registrado, no se pudo asignar el rol o ms-clasificator rechaza el paciente
     * @throws ExternalServiceException (503) si ms-clasificator no responde. En los dos últimos casos se deshace lo creado.
     */
    public Session registerExternal(ExternalIdentity identity, PatientData patient) {
        if (patient == null) {
            throw new InvalidRequestException("Faltan los datos del paciente");
        }
        User existing = this.userRepository.findByEmail(identity.email()).orElse(null);
        Role patientRole = this.patientRole();
        if (existing != null && !this.isPendingExternal(existing)) {
            throw new InvalidRequestException("El correo ya está registrado");
        }
        if (existing != null) {
            return this.completeAsPatient(existing, patientRole, patient, false);
        }
        User newUser = new User();
        newUser.setEmail(identity.email());
        newUser.setName(nameOf(identity));
        User user = this.userService.createWithoutPassword(newUser);
        return this.completeAsPatient(user, patientRole, patient, true);
    }

    /**
     * Usuario que entró por OAuth antes de ADR-027 y quedó sin registro: sin contraseña y sin ningún rol. Los usuarios que
     * crea un administrador siempre tienen contraseña, así que no entran en este caso.
     */
    public boolean isPendingExternal(User user) {
        boolean withoutPassword = user.getPassword() == null || user.getPassword().isBlank();
        if (!withoutPassword) {
            return false;
        }
        List<UserRole> roles = this.userRoleRepository.findByUserId(user.getId());
        return roles == null || roles.isEmpty();
    }

    /** Nombre del usuario de un proveedor externo: el que trae el proveedor o, si no trae, su correo. */
    static String nameOf(ExternalIdentity identity) {
        return identity.name() != null && !identity.name().isBlank() ? identity.name() : identity.email();
    }

    private Role patientRole() {
        return this.defaultRoles.find(DefaultRoles.PATIENT_KEY).orElseThrow(() -> new InvalidRequestException(
                "No se encontró el rol por defecto: " + this.defaultRoles.nameOf(DefaultRoles.PATIENT_KEY)));
    }

    /**
     * Rol patient, paciente en ms-clasificator (ADR-016), perfil vacío, sesión y bienvenida. Si ms-clasificator no crea el
     * paciente, se deshace: el rol siempre, y el usuario si se acaba de crear.
     */
    private Session completeAsPatient(User user, Role patientRole, PatientData patient, boolean createdNow) {
        try {
            this.userRoleService.addUserRole(user.getId(), patientRole.getId());
        } catch (DomainException e) {
            // El usuario queda creado (comportamiento actual).
            throw new InvalidRequestException("Usuario registrado pero no se pudo asignar el rol por defecto: " + e.getMessage());
        }

        try {
            this.patientRegistrar.register(user.getId(), patient);
        } catch (DomainException e) {
            // ADR-016: sin paciente no hay registro. Se deshace para que pueda intentarlo de nuevo con el mismo correo.
            this.undo(user, createdNow);
            throw e;
        }

        // Un usuario de OAuth anterior a ADR-027 ya tiene su perfil.
        if (createdNow) {
            this.profileService.createEmptyFor(user);
        }
        Session session = this.sessionStarter.startActive(user);

        String body = "Hola " + user.getName() + ",\n\n"
                + "Gracias por registrarte en nuestra plataforma.\n"
                + "El equipo de MS Security";
        try {
            this.notificationSender.send(user.getEmail(), body);
        } catch (ExternalServiceException e) {
            // La bienvenida es informativa: su fallo no deshace el registro (ADR-007).
            log.warn("No se pudo enviar el correo de bienvenida");
        }
        return session;
    }

    // Antes de tener perfil ni sesión: solo existen el usuario y su rol. Un usuario que ya existía no se borra.
    private void undo(User user, boolean createdNow) {
        List<UserRole> roles = this.userRoleRepository.findByUserId(user.getId());
        if (roles != null && !roles.isEmpty()) this.userRoleRepository.deleteAll(roles);
        if (createdNow) this.userRepository.delete(user);
        log.info("Registro deshecho: ms-clasificator no creó el paciente");
    }
}
