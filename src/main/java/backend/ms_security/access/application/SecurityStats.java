package backend.ms_security.access.application;

import backend.ms_security.user.domain.User;

import java.util.List;

/**
 * Resumen de ms-security para el Panel del administrador de seguridad.
 *
 * @param users            usuarios registrados
 * @param activeUsers      usuarios distintos con alguna sesión abierta ahora
 * @param openSessions     sesiones abiertas ahora: activas, sin vencer y que no son de recuperar contraseña
 * @param roles            roles
 * @param permissions      permisos
 * @param usersWithoutRole usuarios sin ningún rol: no pueden usar nada protegido
 * @param usersWithoutRoleSample los primeros de ellos por nombre (hasta {@link #SAMPLE_SIZE}), para asignarles un rol
 */
public record SecurityStats(long users, long activeUsers, long openSessions, long roles, long permissions,
                            long usersWithoutRole, List<UserWithoutRole> usersWithoutRoleSample) {

    public static final int SAMPLE_SIZE = 6;

    /** Lo justo para reconocer al usuario y abrirlo: sin contraseña ni otros datos (ADR-009). */
    public record UserWithoutRole(String id, String name, String email) {
        static UserWithoutRole from(User user) {
            return new UserWithoutRole(user.getId(), user.getName(), user.getEmail());
        }
    }
}
