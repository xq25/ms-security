package backend.ms_security.access.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import backend.ms_security.access.domain.Permission;
import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.RolePermission;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.access.application.port.out.PermissionRepository;
import backend.ms_security.access.application.port.out.RolePermissionRepository;
import backend.ms_security.access.application.port.out.UserRoleRepository;
import backend.ms_security.auth.application.port.out.TokenVerifier;
import backend.ms_security.user.domain.User;
import backend.ms_security.user.application.port.out.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class ValidatorsService {

    private static final Logger log = LoggerFactory.getLogger(ValidatorsService.class);
    private final TokenVerifier tokenVerifier;

    private final PermissionRepository thePermissionRepository;

    private final UserRepository theUserRepository;

    private final RolePermissionRepository theRolePermissionRepository;

    private final UserRoleRepository theUserRoleRepository;

    public ValidatorsService(TokenVerifier tokenVerifier,
            PermissionRepository thePermissionRepository,
            UserRepository theUserRepository,
            RolePermissionRepository theRolePermissionRepository,
            UserRoleRepository theUserRoleRepository) {
        this.tokenVerifier = tokenVerifier;
        this.thePermissionRepository = thePermissionRepository;
        this.theUserRepository = theUserRepository;
        this.theRolePermissionRepository = theRolePermissionRepository;
        this.theUserRoleRepository = theUserRoleRepository;
    }

    private static final String BEARER_PREFIX = "Bearer ";

    /**  request : Aqui vienen almacenada la ruta, el metodo, el token y el body.
     *  Usado por permissions-validation. Delega en evaluateRolePermission, asi que la regla es la misma.
     */
    public ValidationResult validationRolePermission(HttpServletRequest request, String url, String method) {
        return this.evaluateRolePermission(request, url, method).getResult();
    }

    /** Evalua si el usuario del token puede usar METODO + URL y, ademas, devuelve quien es y sus roles.
     *  Regla: los ids de la URL se reemplazan por "?" y se busca el permiso en alguno de los roles del usuario.
     *  Usado por authorize (ADR-014) y, a traves de validationRolePermission, por permissions-validation.
     */
    public AuthorizationDecision evaluateRolePermission(HttpServletRequest request, String url, String method) {
        User theUser = this.getUser(request);

        if (theUser == null) {
            log.debug("Token inválido o usuario no encontrado");
            return AuthorizationDecision.invalidToken();
        }

        url = url.replaceAll("[0-9a-fA-F]{24}|\\d+", "?");
        log.debug("Validando permiso {} {}", method, url);

        Permission thePermission = this.thePermissionRepository.findByUrlAndMethod(url, method).orElse(null);
        List<UserRole> roles = this.theUserRoleRepository.findByUserId(theUser.getId());
        List<String> roleNames = this.getRoleNames(roles);

        int i = 0;
        while (i < roles.size()) {
            UserRole actual = roles.get(i);
            Role theRole = actual.getRole();

            if (theRole != null && thePermission != null) {
                RolePermission theRolePermission = this.theRolePermissionRepository
                        .findByRoleIdAndPermissionId(theRole.getId(), thePermission.getId()).orElse(null);
                if (theRolePermission != null) {
                    log.debug("Permiso concedido");
                    return new AuthorizationDecision(ValidationResult.SUCCESS, theUser, roleNames);
                }
            }
            i++;
        }

        log.debug("El usuario no posee el permiso requerido");
        return new AuthorizationDecision(ValidationResult.PERMISSION_DENIED, theUser, roleNames);
    }

    // Nombres de los roles del usuario, sin repetidos y omitiendo roles nulos (DBRef roto).
    private List<String> getRoleNames(List<UserRole> roles) {
        List<String> names = new ArrayList<>();
        for (UserRole userRole : roles) {
            Role theRole = userRole.getRole();
            if (theRole != null && theRole.getName() != null && !names.contains(theRole.getName())) {
                names.add(theRole.getName());
            }
        }
        return names;
    }

    /**Obtiene o analiza el token y decifra dichos datos para poder re armar al usuario
     * request : Contiene el token en el header.
     *
     */
    public User getUser(final HttpServletRequest request) {
        User theUser=null;
        // En la request viene dentro del header un campo especifico Authorization.
        String authorizationHeader = request.getHeader("Authorization");
        // S-8: nunca se registran la cabecera Authorization ni el token (ADR-015).

        // Si en el header autorization viene algo continuamos la validacion
        if (authorizationHeader != null && authorizationHeader.startsWith(BEARER_PREFIX)) {

            String token = authorizationHeader.substring(BEARER_PREFIX.length());// Recortamos todo el autoriztion para quedarnoiss solo con el contenido del token

            // Validamos que el token no haya expirado
            boolean validateToken = this.tokenVerifier.isValid(token);
            if (validateToken){
                // Desactivamos la seccion del usuario.
                log.debug("Token válido");
            }

            // Del token devuelve al usuario
            User theUserFromToken=tokenVerifier.userFrom(token).orElse(null); // instancia de usuario.
            if(theUserFromToken!=null && validateToken) { // Solo precargamos al usuario si el token es valido y existe el usuario para ese token
                //Pre carga del usuario. Tenemos que traer el usuario desde la base de datos ya que este ya contiene las relaciones.
                theUser= this.theUserRepository.findById(theUserFromToken.getId())
                        .orElse(null);

            }
        }

        return theUser;
    }
}

