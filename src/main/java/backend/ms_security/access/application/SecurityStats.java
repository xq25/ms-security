package backend.ms_security.access.application;

/**
 * Resumen de ms-security para el Panel del administrador de seguridad.
 *
 * @param users            usuarios registrados
 * @param activeUsers      usuarios distintos con alguna sesión abierta ahora
 * @param openSessions     sesiones abiertas ahora: activas, sin vencer y que no son de recuperar contraseña
 * @param roles            roles
 * @param permissions      permisos
 * @param usersWithoutRole usuarios sin ningún rol: no pueden usar nada protegido
 */
public record SecurityStats(long users, long activeUsers, long openSessions, long roles, long permissions,
                            long usersWithoutRole) {
}
