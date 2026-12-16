package backend.ms_security.access.application;

import backend.ms_security.access.application.port.out.PermissionRepository;
import backend.ms_security.access.application.port.out.RoleRepository;
import backend.ms_security.access.application.port.out.UserRoleRepository;
import backend.ms_security.auth.application.port.out.SessionRepository;
import backend.ms_security.user.application.port.out.UserRepository;
import backend.ms_security.user.domain.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Date;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Resumen de seguridad para el Panel (GET /api/security-stats). */
@ExtendWith(MockitoExtension.class)
class SecurityStatsServiceTest {

    @Mock private UserRepository users;
    @Mock private RoleRepository roles;
    @Mock private PermissionRepository permissions;
    @Mock private UserRoleRepository userRoles;
    @Mock private SessionRepository sessions;
    @InjectMocks private SecurityStatsService service;

    @Test
    @DisplayName("junta los conteos; usuarios sin rol = los que no aparecen en ninguna asignación, con los primeros por nombre")
    void resumen() {
        when(users.count()).thenReturn(42L);
        when(sessions.countUsersWithOpenSessionAt(any())).thenReturn(5L);
        when(sessions.countOpenAt(any())).thenReturn(7L);
        when(roles.count()).thenReturn(5L);
        when(permissions.count()).thenReturn(118L);
        when(userRoles.findUserIdsWithRole()).thenReturn(Set.of("u-1", "u-2"));
        when(users.countExcluding(Set.of("u-1", "u-2"))).thenReturn(2L);
        when(users.findExcluding(Set.of("u-1", "u-2"), SecurityStats.SAMPLE_SIZE))
                .thenReturn(List.of(new User("u-3", "Ana", "ana@test.local", "hash")));

        SecurityStats stats = service.get();

        assertEquals(new SecurityStats(42, 5, 7, 5, 118, 2,
                List.of(new SecurityStats.UserWithoutRole("u-3", "Ana", "ana@test.local"))), stats);
    }

    @Test
    @DisplayName("las sesiones se cuentan en el mismo instante, el de la consulta")
    void mismoInstante() {
        when(userRoles.findUserIdsWithRole()).thenReturn(Set.of());
        Date before = new Date();

        service.get();

        ArgumentCaptor<Date> open = ArgumentCaptor.forClass(Date.class);
        ArgumentCaptor<Date> usersAt = ArgumentCaptor.forClass(Date.class);
        verify(sessions).countOpenAt(open.capture());
        verify(sessions).countUsersWithOpenSessionAt(usersAt.capture());
        assertSame(open.getValue(), usersAt.getValue());
        assertFalse(open.getValue().before(before));
    }
}
