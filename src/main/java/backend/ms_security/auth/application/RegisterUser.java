package backend.ms_security.auth.application;

import backend.ms_security.access.application.UserRoleService;
import backend.ms_security.access.application.DefaultRoles;
import backend.ms_security.access.domain.Role;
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
 * Registro público: usuario, rol por defecto, paciente en ms-clasificator (ADR-016), perfil vacío, sesión y correo de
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

        Role patientRole = this.defaultRoles.find(DefaultRoles.PATIENT_KEY).orElseThrow(() -> new InvalidRequestException(
                "No se encontró el rol por defecto: " + this.defaultRoles.nameOf(DefaultRoles.PATIENT_KEY)));
        if (emailTaken) {
            throw new InvalidRequestException("El correo ya está registrado");
        }

        User user = this.userService.create(newUser);

        try {
            this.userRoleService.addUserRole(user.getId(), patientRole.getId());
        } catch (DomainException e) {
            // El usuario queda creado (comportamiento actual).
            throw new InvalidRequestException("Usuario registrado pero no se pudo asignar el rol por defecto: " + e.getMessage());
        }

        try {
            this.patientRegistrar.register(user.getId(), patient);
        } catch (DomainException e) {
            // ADR-016: sin paciente no hay registro. Se deshace el usuario para que pueda intentarlo de nuevo con el mismo correo.
            this.undo(user);
            throw e;
        }

        this.profileService.createEmptyFor(user);
        Session session = this.sessionStarter.startActive(user);

        String body = "Hola " + newUser.getName() + ",\n\n"
                + "Gracias por registrarte en nuestra plataforma.\n"
                + "El equipo de MS Security";
        try {
            this.notificationSender.send(newUser.getEmail(), body);
        } catch (ExternalServiceException e) {
            // La bienvenida es informativa: su fallo no deshace el registro (ADR-007).
            log.warn("No se pudo enviar el correo de bienvenida");
        }
        return session;
    }

    // Antes de tener perfil ni sesión: solo existen el usuario y su rol.
    private void undo(User user) {
        List<UserRole> roles = this.userRoleRepository.findByUserId(user.getId());
        if (roles != null && !roles.isEmpty()) this.userRoleRepository.deleteAll(roles);
        this.userRepository.delete(user);
        log.info("Registro deshecho: ms-clasificator no creó el paciente");
    }
}
