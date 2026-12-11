package backend.ms_security.integration.application;

import backend.ms_security.access.application.UserRoleService;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.shared.domain.exception.DomainException;
import backend.ms_security.shared.domain.exception.InvalidRequestException;
import backend.ms_security.user.application.port.out.UserRepository;
import backend.ms_security.user.domain.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Optional;

/**
 * Lo que hay detrás de las rutas getway/security/api/** que usa ms-clasificator (plan 7.1). Antes: SecurityGetwayService.
 */
@Service
public class InternalService {

    private static final Logger log = LoggerFactory.getLogger(InternalService.class);

    private final String defaultPatientRoleId;

    private final String defaultDoctorRoleId;

    private final UserRepository userRepository;

    private final UserRoleService userRoleService;

    public InternalService(@Value("${default.role.patient}") String defaultPatientRoleId,
            @Value("${default.role.doctor}") String defaultDoctorRoleId,
            UserRepository userRepository,
            UserRoleService userRoleService) {
        this.defaultPatientRoleId = defaultPatientRoleId;
        this.defaultDoctorRoleId = defaultDoctorRoleId;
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
     * Asigna uno de los roles por defecto ("doctor" o "patient", sin distinguir mayúsculas).
     *
     * @throws InvalidRequestException (400) en cualquier error: usuario inexistente, rol no permitido o el error de
     *                                 UserRoleService. El contrato con ms-clasificator responde 400 en todos los casos.
     */
    public UserRole assignDefaultRole(String userId, String roleKey) {
        if (this.userRepository.findById(userId).isEmpty()) {
            throw new InvalidRequestException("Usuario no encontrado");
        }

        String roleId = this.resolveRoleId(roleKey);
        if (roleId == null) {
            throw new InvalidRequestException("Rol no permitido");
        }
        log.debug("Validaciones exitosas");

        try {
            return this.userRoleService.addUserRole(userId, roleId);
        } catch (DomainException e) {
            // Por ejemplo B-4 ("ya tiene asignado este rol"), que en UserRoleService es NotFoundException (404).
            throw new InvalidRequestException(e.getMessage());
        }
    }

    // Si se agregan más roles por defecto, se cargan desde las propiedades y se agregan aquí.
    private String resolveRoleId(String roleKey) {
        Map<String, String> allowedRoles = Map.of(
                "doctor", this.defaultDoctorRoleId,
                "patient", this.defaultPatientRoleId
        );
        return allowedRoles.get(roleKey.toLowerCase());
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
