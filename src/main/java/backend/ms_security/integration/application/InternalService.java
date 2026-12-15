package backend.ms_security.integration.application;

import backend.ms_security.access.application.DefaultRoles;
import backend.ms_security.access.application.UserRoleService;
import backend.ms_security.access.application.port.out.UserRoleRepository;
import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.shared.domain.exception.DomainException;
import backend.ms_security.shared.domain.exception.InvalidRequestException;
import backend.ms_security.user.application.port.out.UserRepository;
import backend.ms_security.user.domain.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Lo que hay detrás de las rutas getway/security/api/** que usa ms-clasificator (plan 7.1). Antes: SecurityGetwayService.
 */
@Service
public class InternalService {

    private static final Logger log = LoggerFactory.getLogger(InternalService.class);

    private final DefaultRoles defaultRoles;

    private final UserRoleRepository userRoleRepository;

    private final UserRepository userRepository;

    private final UserRoleService userRoleService;

    public InternalService(DefaultRoles defaultRoles,
            UserRoleRepository userRoleRepository,
            UserRepository userRepository,
            UserRoleService userRoleService) {
        this.defaultRoles = defaultRoles;
        this.userRoleRepository = userRoleRepository;
        this.userRepository = userRepository;
        this.userRoleService = userRoleService;
    }

    public boolean existUserById(String userId) {
        return this.userRepository.findById(userId).isPresent();
    }

    public boolean existUserByEmail(String email) {
        return this.userRepository.findByEmail(email).isPresent();
    }

    public Optional<User> findUserByEmail(String email) {
        return this.userRepository.findByEmail(email);
    }

    /**
     * Asigna uno de los roles por defecto ("doctor" o "patient", sin distinguir mayúsculas). Si ya lo tiene, responde la
     * asignación que existe (ADR-016).
     *
     * @throws InvalidRequestException (400) en cualquier error: usuario inexistente, rol no permitido o el error de
     *                                 UserRoleService. El contrato con ms-clasificator responde 400 en todos los casos.
     */
    public UserRole assignDefaultRole(String userId, String roleKey) {
        if (this.userRepository.findById(userId).isEmpty()) {
            throw new InvalidRequestException("Usuario no encontrado");
        }

        Role role = this.defaultRoles.find(roleKey).orElseThrow(() -> new InvalidRequestException("Rol no permitido"));
        // ADR-016: idempotente. Si ya lo tiene (por ejemplo, patient desde el registro), responde la asignación que existe.
        Optional<UserRole> current = this.userRoleRepository.findByUserIdAndRoleId(userId, role.getId());
        if (current.isPresent()) {
            return current.get();
        }
        log.debug("Validaciones exitosas");

        try {
            return this.userRoleService.addUserRole(userId, role.getId());
        } catch (DomainException e) {
            // Por ejemplo B-4 ("ya tiene asignado este rol"), que en UserRoleService es NotFoundException (404).
            throw new InvalidRequestException(e.getMessage());
        }
    }


    /** Nombre del usuario, o null si no existe. */
    public String getUserNameById(String userId) {
        return this.userRepository.findById(userId).map(User::getName).orElse(null);
    }

    /** Correo del usuario, o null si no existe. */
    public String getUserEmailById(String userId) {
        return this.userRepository.findById(userId).map(User::getEmail).orElse(null);
    }
}
