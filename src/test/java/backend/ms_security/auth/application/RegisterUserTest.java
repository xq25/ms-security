package backend.ms_security.auth.application;

import backend.ms_security.access.application.DefaultRoles;
import backend.ms_security.access.application.UserRoleService;
import backend.ms_security.access.application.port.out.RoleRepository;
import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.auth.application.port.out.NotificationSender;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.shared.domain.exception.ExternalServiceException;
import backend.ms_security.shared.domain.exception.ConflictException;
import backend.ms_security.user.application.ProfileService;
import backend.ms_security.user.application.UserService;
import backend.ms_security.user.application.port.out.UserRepository;
import backend.ms_security.user.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static backend.ms_security.support.DomainAssertions.assertInvalidRequest;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Caracterización del registro público (ADR-005). Antes: SecurityServiceTest.Register. */
@ExtendWith(MockitoExtension.class)
class RegisterUserTest {

    private static final String USER_ID = "665f1c2a9b1e8a3d4c5b6a71";
    private static final String EMAIL = "ana@test.local";
    private static final String ROLE_ID = "r-patient";

    @Mock private UserRepository userRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private UserService userService;
    @Mock private UserRoleService userRoleService;
    @Mock private ProfileService profileService;
    @Mock private SessionStarter sessionStarter;
    @Mock private NotificationSender notificationSender;

    private RegisterUser registerUser;
    private User newUser;
    private User storedUser;
    private final Role patientRole = new Role(ROLE_ID, "patient", "");

    @BeforeEach
    void setUp() {
        registerUser = new RegisterUser(userRepository, new DefaultRoles(roleRepository, "patient", "doctor"), userService,
                userRoleService, profileService, sessionStarter, notificationSender);
        newUser = new User(null, "Ana", EMAIL, "Clave123");
        storedUser = new User(USER_ID, "Ana", EMAIL, "hash");
    }

    private Session stubSuccessfulRegister() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());
        when(roleRepository.findByName("patient")).thenReturn(Optional.of(patientRole));
        when(userService.create(newUser)).thenReturn(storedUser);
        when(userRoleService.addUserRole(USER_ID, ROLE_ID)).thenReturn(new UserRole(storedUser, patientRole));
        Session session = new Session("s-1", "jwt", null, "NOT-FOUND", storedUser);
        when(sessionStarter.startActive(storedUser)).thenReturn(session);
        return session;
    }

    @Test
    @DisplayName("ADR-019: sin los datos del usuario ({\"user\"} ausente) responde 400; antes, 500")
    void sinUsuario() {
        assertInvalidRequest("Faltan los datos del usuario", () -> registerUser.register(null));
        verifyNoInteractions(userService, userRepository);
    }

    @Test
    @DisplayName("crea usuario, rol, perfil y sesión activa, envía la bienvenida y devuelve la sesión")
    void registroCorrecto() {
        Session session = stubSuccessfulRegister();

        assertSame(session, registerUser.register(newUser));

        verify(profileService).createEmptyFor(storedUser);
        verify(sessionStarter).startActive(storedUser);
        verify(notificationSender).send(eq(EMAIL), contains("Gracias por registrarte"));
    }

    @Test
    @DisplayName("ADR-007: si el correo de bienvenida falla, el registro igual responde la sesión")
    void bienvenidaFallida() {
        Session session = stubSuccessfulRegister();
        doThrow(new ExternalServiceException("caído")).when(notificationSender).send(eq(EMAIL), anyString());

        assertSame(session, registerUser.register(newUser));
    }

    @Test
    @DisplayName("S-1 corregido: asigna siempre el rol patient de la configuración (default.role.patient)")
    void asignaSiempreElRolDeLaConfiguracion() {
        stubSuccessfulRegister();

        registerUser.register(newUser);

        verify(roleRepository).findByName("patient");
        verify(userRoleService).addUserRole(USER_ID, ROLE_ID);
    }

    @Test
    @DisplayName("si el rol de la configuración no existe: 400 y no crea el usuario")
    void rolInexistente() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());
        when(roleRepository.findByName("patient")).thenReturn(Optional.empty());

        assertInvalidRequest("No se encontró el rol por defecto: patient", () -> registerUser.register(newUser));
        verify(userService, never()).create(any());
    }

    @Test
    @DisplayName("si el correo ya existe: 400 y no crea nada")
    void correoRepetido() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(storedUser));
        when(roleRepository.findByName("patient")).thenReturn(Optional.of(patientRole));

        assertInvalidRequest("El correo ya está registrado", () -> registerUser.register(newUser));
        verify(userService, never()).create(any());
        verifyNoInteractions(sessionStarter, notificationSender);
    }

    @Test
    @DisplayName("si no se puede asignar el rol: 400, pero el usuario queda creado")
    void falloAlAsignarRol() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());
        when(roleRepository.findByName("patient")).thenReturn(Optional.of(patientRole));
        when(userService.create(newUser)).thenReturn(storedUser);
        when(userRoleService.addUserRole(USER_ID, ROLE_ID)).thenThrow(new ConflictException("El usuario ya tiene asignado este rol"));

        assertInvalidRequest("Usuario registrado pero no se pudo asignar el rol por defecto: El usuario ya tiene asignado este rol",
                () -> registerUser.register(newUser));
        verify(userService).create(newUser);
        verifyNoInteractions(profileService, sessionStarter);
    }
}
