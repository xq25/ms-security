package backend.ms_security.access.application;

import backend.ms_security.access.application.port.out.PermissionRepository;
import backend.ms_security.access.application.port.out.RoleRepository;
import backend.ms_security.access.application.port.out.UserRoleRepository;
import backend.ms_security.auth.application.port.out.SessionRepository;
import backend.ms_security.user.application.port.out.UserRepository;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.Set;

/** Conteos de ms-security en una sola consulta para el Panel (GET /api/security-stats). */
@Service
public class SecurityStatsService {

    private final UserRepository users;
    private final RoleRepository roles;
    private final PermissionRepository permissions;
    private final UserRoleRepository userRoles;
    private final SessionRepository sessions;

    public SecurityStatsService(UserRepository users, RoleRepository roles, PermissionRepository permissions,
                                UserRoleRepository userRoles, SessionRepository sessions) {
        this.users = users;
        this.roles = roles;
        this.permissions = permissions;
        this.userRoles = userRoles;
        this.sessions = sessions;
    }

    public SecurityStats get() {
        Date now = new Date();
        Set<String> withRole = this.userRoles.findUserIdsWithRole();
        return new SecurityStats(
                this.users.count(),
                this.sessions.countUsersWithOpenSessionAt(now),
                this.sessions.countOpenAt(now),
                this.roles.count(),
                this.permissions.count(),
                this.users.countExcluding(withRole),
                this.users.findExcluding(withRole, SecurityStats.SAMPLE_SIZE).stream()
                        .map(SecurityStats.UserWithoutRole::from).toList());
    }
}
