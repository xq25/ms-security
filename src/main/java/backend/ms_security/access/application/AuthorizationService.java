package backend.ms_security.access.application;

import backend.ms_security.access.application.port.out.PermissionRepository;
import backend.ms_security.access.application.port.out.RolePermissionRepository;
import backend.ms_security.access.application.port.out.UserRoleRepository;
import backend.ms_security.access.domain.Permission;
import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.RoutePattern;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.auth.application.port.out.SessionRepository;
import backend.ms_security.auth.application.port.out.TokenVerifier;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.user.domain.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Regla de acceso por ruta (ADR-007, ADR-014): decide si el usuario del token puede usar MÉTODO + URL.
 * La usan el SecurityInterceptor y las rutas permissions-validation y authorize. Antes: ValidatorsService.
 */
@Service
public class AuthorizationService {

    private static final Logger log = LoggerFactory.getLogger(AuthorizationService.class);

    private final TokenVerifier tokenVerifier;

    private final PermissionRepository thePermissionRepository;


    private final RolePermissionRepository theRolePermissionRepository;

    private final UserRoleRepository theUserRoleRepository;
    private final SessionRepository sessionRepository;

    public AuthorizationService(TokenVerifier tokenVerifier,
            PermissionRepository thePermissionRepository,
            RolePermissionRepository theRolePermissionRepository,
            UserRoleRepository theUserRoleRepository,
            SessionRepository sessionRepository) {
        this.tokenVerifier = tokenVerifier;
        this.thePermissionRepository = thePermissionRepository;
        this.theRolePermissionRepository = theRolePermissionRepository;
        this.theUserRoleRepository = theUserRoleRepository;
        this.sessionRepository = sessionRepository;
    }

    /**
     * Evalúa si el usuario del token puede usar MÉTODO + URL y devuelve, además, quién es y sus roles.
     * Regla (ADR-013, opción B): la URL real se compara por patrón con los permisos del método ({@link RoutePattern});
     * se concede si alguno de los roles del usuario tiene alguno de los permisos que coinciden.
     *
     * @param token token de la cabecera Authorization sin el prefijo "Bearer ", o null si no vino
     */
    public AuthorizationDecision evaluate(String token, String url, String method) {
        LiveToken live = this.resolve(token);

        if (live == null) {
            log.debug("Token inválido o usuario no encontrado");
            return AuthorizationDecision.invalidToken();
        }
        User theUser = live.user();
        Session session = live.session();
        if (session.isPasswordReset()) {
            return this.passwordResetDecision(theUser, session, url, method);
        }

        log.debug("Validando permiso {}", method);
        // ADR-013 (opción B): una consulta trae los permisos del método y se comparan por patrón en memoria.
        final String path = url;
        List<String> permissionIds = this.thePermissionRepository.findByMethod(method).stream()
                .filter(p -> RoutePattern.matches(p.getUrl(), path))
                .map(Permission::getId)
                .toList();
        List<UserRole> roles = this.theUserRoleRepository.findByUserId(theUser.getId());
        List<String> roleNames = this.getRoleNames(roles);
        List<String> roleIds = roles.stream().map(UserRole::getRole).filter(Objects::nonNull).map(Role::getId).toList();

        // R-1 (ADR-023): una sola consulta para todos los roles, en vez de una (con sus referencias) por rol.
        if (!permissionIds.isEmpty() && !roleIds.isEmpty()
                && this.theRolePermissionRepository.existsByRoleIdsAndPermissionIds(roleIds, permissionIds)) {
            log.debug("Permiso concedido");
            return new AuthorizationDecision(ValidationResult.SUCCESS, theUser, roleNames, session.getId(), null);
        }

        log.debug("El usuario no posee el permiso requerido");
        return new AuthorizationDecision(ValidationResult.PERMISSION_DENIED, theUser, roleNames, session.getId(), null);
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
     * Sesión de recuperar contraseña (ADR-014, S-5): solo PUT /api/users/{propio}/password, sin consultar permisos ni
     * roles. Cualquier otra ruta (también las de ms-clasificator vía authorize) responde como token inválido (401).
     */
    private AuthorizationDecision passwordResetDecision(User user, Session session, String url, String method) {
        boolean ownPasswordChange = "PUT".equalsIgnoreCase(method)
                && ("/api/users/" + user.getId() + "/password").equals(url);
        if (!ownPasswordChange) {
            log.debug("Sesión de recuperar contraseña fuera de su única ruta");
            return AuthorizationDecision.invalidToken();
        }
        return new AuthorizationDecision(ValidationResult.SUCCESS, user, List.of(), session.getId(), session.getScope());
    }

    /** Usuario del token; ver resolve. */
    User resolveUser(String token) {
        LiveToken live = this.resolve(token);
        return live == null ? null : live.user();
    }

    /**
     * Usuario del token, leído de la base junto con su sesión (ADR-023), y su sesión. null si no hay token, si es inválido,
     * si el usuario ya no existe o si el token no corresponde a una sesión viva (ADR-014, S-3): la sesión del sid debe
     * existir, estar activa (2FA superado, sin logout) y guardar este mismo token. S-8: nunca se registra el token.
     */
    private LiveToken resolve(String token) {
        if (token == null || !this.tokenVerifier.isValid(token)) {
            return null;
        }
        User theUserFromToken = this.tokenVerifier.userFrom(token).orElse(null);
        Session session = theUserFromToken == null ? null : this.liveSession(token);
        if (session == null) {
            return null;
        }
        // R-1 (ADR-023): el usuario llega leído de la base con la sesión (su @DBRef); no se vuelve a leer. Si ya no
        // existe la referencia queda en null; si no es el del token, la sesión no le pertenece.
        User user = session.getUser();
        if (user == null || !Objects.equals(user.getId(), theUserFromToken.getId())) {
            return null;
        }
        log.debug("Token válido con sesión activa");
        return new LiveToken(user, session);
    }

    private Session liveSession(String token) {
        String sessionId = this.tokenVerifier.sessionIdFrom(token).orElse(null);
        Session session = sessionId == null ? null : this.sessionRepository.findById(sessionId).orElse(null);
        if (session != null && session.isActive() && token.equals(session.getToken())) {
            return session;
        }
        log.debug("El token no corresponde a una sesión activa");
        return null;
    }

    private record LiveToken(User user, Session session) {
    }
}
