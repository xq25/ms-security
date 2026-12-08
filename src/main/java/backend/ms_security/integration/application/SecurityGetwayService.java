package backend.ms_security.integration.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import backend.ms_security.access.application.UserRoleService;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.shared.api.ApiResponse;
import backend.ms_security.user.application.UserService;
import backend.ms_security.user.domain.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Map;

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
        User theUserValidation = this.theUserService.findByEmail(email).getData();
        return theUserValidation != null;
    }

    public ApiResponse<User> findUserByEmail(String email){
        return this.theUserService.findByEmail(email);
    }

    // Funcion de comunicacion entre ms que permite asignar roles (Siempre y cuando sean por defecto), dentro del sistema
    public ApiResponse<UserRole> assignDefaultRole(String userId, String roleKey) {

        User theUser = this.theUserService.findById(userId).getData();

        if (theUser == null) {
            return ApiResponse.error("Usuario no encontrado");
        }

        String roleId = resolveRoleId(roleKey);

        if (roleId == null) {
            return ApiResponse.error("Rol no permitido");
        }
        log.debug("Validaciones exitosas");
        // Devolvemos la misma respuesta, sea un fallo o un acierto
        return this.theUserRoleService.addUserRole(userId, roleId);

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
         ApiResponse<User> user = theUserService.findById(user_id);
         if (user.isSuccess()){
             return user.getData().getName();
         }
         return null;
    }

    public String getUserEmailById(String user_id){
         ApiResponse<User> user = theUserService.findById(user_id);
         if (user.isSuccess()){
             return user.getData().getEmail();
         }
         return null;
     }

}
