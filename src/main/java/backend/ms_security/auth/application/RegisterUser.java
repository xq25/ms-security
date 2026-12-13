package backend.ms_security.auth.application;

import backend.ms_security.access.application.UserRoleService;
import backend.ms_security.access.application.port.out.RoleRepository;
import backend.ms_security.auth.application.port.out.NotificationSender;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.shared.domain.exception.DomainException;
import backend.ms_security.shared.domain.exception.ExternalServiceException;
import backend.ms_security.shared.domain.exception.InvalidRequestException;
import backend.ms_security.user.application.ProfileService;
import backend.ms_security.user.application.UserService;
import backend.ms_security.user.application.port.out.UserRepository;
import backend.ms_security.user.domain.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Registro público: usuario, rol por defecto, perfil vacío, sesión y correo de bienvenida. */
@Service
public class RegisterUser {

    private static final Logger log = LoggerFactory.getLogger(RegisterUser.class);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final UserService userService;
    private final UserRoleService userRoleService;
    private final ProfileService profileService;
    private final SessionStarter sessionStarter;
    private final NotificationSender notificationSender;

    // Rol que recibe todo usuario registrado por la ruta pública: lo decide el servidor, nunca el cliente (ADR-014, S-1).
    private final String defaultPatientRoleId;

    public RegisterUser(UserRepository userRepository,
            RoleRepository roleRepository,
            UserService userService,
            UserRoleService userRoleService,
            ProfileService profileService,
            SessionStarter sessionStarter,
            NotificationSender notificationSender,
            @Value("${default.role.patient}") String defaultPatientRoleId) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.userService = userService;
        this.userRoleService = userRoleService;
        this.profileService = profileService;
        this.sessionStarter = sessionStarter;
        this.notificationSender = notificationSender;
        this.defaultPatientRoleId = defaultPatientRoleId;
    }

    /**
     * @throws InvalidRequestException (400) si faltan los datos del usuario, su correo o su contraseña (ADR-019),
     *         si falta el rol por defecto, el correo ya existe o no se pudo asignar el rol
     */
    public Session register(User newUser) {
        if (newUser == null) {
            throw new InvalidRequestException("Faltan los datos del usuario");
        }
        boolean emailTaken = this.userRepository.findByEmail(newUser.getEmail()).isPresent();

        if (this.roleRepository.findById(this.defaultPatientRoleId).isEmpty()) {
            throw new InvalidRequestException("No se encontró el rol por defecto con ID: " + this.defaultPatientRoleId);
        }
        if (emailTaken) {
            throw new InvalidRequestException("El correo ya está registrado");
        }

        User user = this.userService.create(newUser);

        try {
            this.userRoleService.addUserRole(user.getId(), this.defaultPatientRoleId);
        } catch (DomainException e) {
            // El usuario queda creado (comportamiento actual).
            throw new InvalidRequestException("Usuario registrado pero no se pudo asignar el rol por defecto: " + e.getMessage());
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
}
