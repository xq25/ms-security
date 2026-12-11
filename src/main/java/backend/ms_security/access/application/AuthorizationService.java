package backend.ms_security.access.application;

import backend.ms_security.access.application.port.out.PermissionRepository;
import backend.ms_security.access.application.port.out.RolePermissionRepository;
import backend.ms_security.access.application.port.out.UserRoleRepository;
import backend.ms_security.access.domain.Permission;
import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.RolePermission;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.auth.application.port.out.SessionRepository;
import backend.ms_security.auth.application.port.out.TokenVerifier;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.user.application.port.out.UserRepository;
import backend.ms_security.user.domain.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Regla de acceso por ruta (ADR-007, ADR-014): decide si el usuario del token puede usar MÉTODO + URL.
 * La usan el SecurityInterceptor y las rutas permissions-validation y authorize. Antes: ValidatorsService.
 */
@Service
public class AuthorizationService {

    private static final Logger log = LoggerFactory.getLogger(AuthorizationService.class);

    private final TokenVerifier tokenVerifier;

    private final PermissionRepository thePermissionRepository;

    private final UserRepository theUserRepository;

    private final RolePermissionRepository theRolePermissionRepository;

    private final UserRoleRepository theUserRoleRepository;
    private final SessionRepository sessionRepository;

    public AuthorizationService(TokenVerifier tokenVerifier,
            PermissionRepository thePermissionRepository,
            UserRepository theUserRepository,
            RolePermissionRepository theRolePermissionRepository,
            UserRoleRepository theUserRoleRepository,
            SessionRepository sessionRepository) {
        this.tokenVerifier = tokenVerifier;
        this.thePermissionRepository = thePermissionRepository;
        this.theUserRepository = theUserRepository;
        this.theRolePermissionRepository = theRolePermissionRepository;
        this.theUserRoleRepository = theUserRoleRepository;
        this.sessionRepository = sessionRepository;
    }

    /**
     * Evalúa si el usuario del token puede usar MÉTODO + URL y devuelve, además, quién es y sus roles.
     * Regla: los ids de la URL se reemplazan por "?" y se busca el permiso en alguno de los roles del usuario.
     *
     * @param token token de la cabecera Authorization sin el prefijo "Bearer ", o null si no vino
     */
    public AuthorizationDecision evaluate(String token, String url, String method) {
        User theUser = this.resolveUser(token);

        if (theUser == null) {
            log.debug("Token inválido o usuario no encontrado");
            return AuthorizationDecision.invalidToken();
        }

        url = url.replaceAll("[0-9a-fA-F]{24}|\\d+", "?");
        log.debug("Validando permiso {} {}", method, url);

        Permission thePermission = this.thePermissionRepository.findByUrlAndMethod(url, method).orElse(null);
        List<UserRole> roles = this.theUserRoleRepository.findByUserId(theUser.getId());
        List<String> roleNames = this.getRoleNames(roles);

        for (UserRole actual : roles) {
            Role theRole = actual.getRole();

            if (theRole != null && thePermission != null) {
                RolePermission theRolePermission = this.theRolePermissionRepository
                        .findByRoleIdAndPermissionId(theRole.getId(), thePermission.getId()).orElse(null);
                if (theRolePermission != null) {
                    log.debug("Permiso concedido");
                    return new AuthorizationDecision(ValidationResult.SUCCESS, theUser, roleNames);
                }
            }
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

    /**
     * Usuario del token, leído de la base para traer sus relaciones. null si no hay token, si es inválido, si el
     * usuario ya no existe o si el token no corresponde a una sesión viva (ADR-014, S-3): la sesión del sid debe
     * existir, estar activa (2FA superado, sin logout) y guardar este mismo token. S-8: nunca se registra el token.
     */
    User resolveUser(String token) {
        if (token == null || !this.tokenVerifier.isValid(token)) {
            return null;
        }
        User theUserFromToken = this.tokenVerifier.userFrom(token).orElse(null);
        if (theUserFromToken == null || !this.isLiveSession(token)) {
            return null;
        }
        log.debug("Token válido con sesión activa");
        return this.theUserRepository.findById(theUserFromToken.getId()).orElse(null);
    }

    private boolean isLiveSession(String token) {
        String sessionId = this.tokenVerifier.sessionIdFrom(token).orElse(null);
        Session session = sessionId == null ? null : this.sessionRepository.findById(sessionId).orElse(null);
        boolean live = session != null && session.isActive() && token.equals(session.getToken());
        if (!live) {
            log.debug("El token no corresponde a una sesión activa");
        }
        return live;
    }
}
