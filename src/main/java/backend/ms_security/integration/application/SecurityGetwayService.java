package backend.ms_security.integration.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import backend.ms_security.access.application.UserRoleService;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.shared.api.ApiResponse;
import backend.ms_security.shared.domain.exception.DomainException;
import backend.ms_security.shared.domain.exception.NotFoundException;
import backend.ms_security.user.application.UserService;
import backend.ms_security.user.domain.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.function.Supplier;

@Service
public class SecurityGetwayService {

    private static final Logger log = LoggerFactory.getLogger(SecurityGetwayService.class);
    private final String DEFAULT_PATIENT_ID;

    private final String DEFAULT_DOCTOR_ID;

    private final UserService theUserService;

    private final UserRoleService theUserRoleService;

    public SecurityGetwayService(@Value("${default.role.patient}") String DEFAULT_PATIENT_ID,
            @Value("${default.role.doctor}") String DEFAULT_DOCTOR_ID,
            UserService theUserService,
            UserRoleService theUserRoleService) {
        this.DEFAULT_PATIENT_ID = DEFAULT_PATIENT_ID;
        this.DEFAULT_DOCTOR_ID = DEFAULT_DOCTOR_ID;
        this.theUserService = theUserService;
        this.theUserRoleService = theUserRoleService;
    }

    public boolean existUserById(String user_id) {
        return this.theUserService.existUserById(user_id);
    }

    public boolean existUserByEmail(String email) {
        User theUserValidation = orNull(() -> this.theUserService.findByEmail(email));
        return theUserValidation != null;
    }

    public ApiResponse<User> findUserByEmail(String email){
        try {
            return ApiResponse.success(this.theUserService.findByEmail(email), "Usuario encontrado");
        } catch (DomainException e) {
            return ApiResponse.error(e.getMessage());
        }
    }

    // Funcion de comunicacion entre ms que permite asignar roles (Siempre y cuando sean por defecto), dentro del sistema
    public ApiResponse<UserRole> assignDefaultRole(String userId, String roleKey) {

        User theUser = orNull(() -> this.theUserService.findById(userId));

        if (theUser == null) {
            return ApiResponse.error("Usuario no encontrado");
        }

        String roleId = resolveRoleId(roleKey);

        if (roleId == null) {
            return ApiResponse.error("Rol no permitido");
        }
        log.debug("Validaciones exitosas");
        // Devolvemos la misma respuesta, sea un fallo o un acierto
        try {
            return ApiResponse.success(this.theUserRoleService.addUserRole(userId, roleId), "Rol asignado al usuario correctamente");
        } catch (DomainException e) {
            return ApiResponse.error(e.getMessage());
        }

    }

    // Si se van a agregar mas roles por defecto hay que cargarloss desde el propierties y agregarlos aqui
    private String resolveRoleId(String roleKey) {

        Map<String, String> allowedRoles = Map.of(
                "doctor", DEFAULT_DOCTOR_ID,
                "patient", DEFAULT_PATIENT_ID
        );

        return allowedRoles.get(roleKey.toLowerCase());
    }

    public String getUserNameById(String user_id){
         User user = orNull(() -> theUserService.findById(user_id));
         return user != null ? user.getName() : null;
    }

    public String getUserEmailById(String user_id){
         User user = orNull(() -> theUserService.findById(user_id));
         return user != null ? user.getEmail() : null;
     }

    // Temporal (fase 2, hasta la fase 3): los servicios CRUD ahora lanzan NotFoundException.
    // Aquí se conserva el comportamiento anterior y las respuestas a ms-clasificator no cambian (plan, 7.1).
    private static <T> T orNull(Supplier<T> lookup) {
        try {
            return lookup.get();
        } catch (NotFoundException e) {
            return null;
        }
    }
}
