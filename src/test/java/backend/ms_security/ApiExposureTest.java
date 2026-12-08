package backend.ms_security;

import backend.ms_security.access.api.UserRoleController;
import backend.ms_security.access.application.UserRoleService;
import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.auth.api.SessionController;
import backend.ms_security.auth.application.SessionService;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.shared.api.ApiResponse;
import backend.ms_security.user.api.ProfileController;
import backend.ms_security.user.api.UserController;
import backend.ms_security.user.application.ProfileService;
import backend.ms_security.user.application.UserService;
import backend.ms_security.user.domain.Profile;
import backend.ms_security.user.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Date;
import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Qué datos sensibles salen hoy en el JSON de la API (P-2, S-9). Usa los controladores reales y la
 * serialización de Spring MVC; los servicios devuelven entidades como lo hacen hoy.
 * Cuando se apliquen ADR-009 y ADR-015, estas pruebas pasan a comprobar que esos campos NO salen.
 */
class ApiExposureTest {

    private static final String HASH = "8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92";

    private UserService userService;
    private SessionService sessionService;
    private ProfileService profileService;
    private UserRoleService userRoleService;
    private MockMvc mockMvc;
    private User user;

    @BeforeEach
    void setUp() {
        userService = mock(UserService.class);
        sessionService = mock(SessionService.class);
        profileService = mock(ProfileService.class);
        userRoleService = mock(UserRoleService.class);

        UserController users = new UserController();
        ReflectionTestUtils.setField(users, "theUserService", userService);
        SessionController sessions = new SessionController();
        ReflectionTestUtils.setField(sessions, "theSessionService", sessionService);
        ProfileController profiles = new ProfileController();
        ReflectionTestUtils.setField(profiles, "theProfileService", profileService);
        UserRoleController userRoles = new UserRoleController();
        ReflectionTestUtils.setField(userRoles, "theUserRoleService", userRoleService);

        mockMvc = MockMvcBuilders.standaloneSetup(users, sessions, profiles, userRoles).build();
        user = new User("u-1", "Ana", "ana@test.local", HASH);
    }

    @Test
    @DisplayName("BUG CONOCIDO P-2: GET /api/users/{id} devuelve el hash de la contraseña")
    void usuarioConHash() throws Exception {
        when(userService.findById("u-1")).thenReturn(ApiResponse.success(user, "Usuario encontrado"));

        mockMvc.perform(get("/api/users/u-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.password").value(HASH));
    }

    @Test
    @DisplayName("BUG CONOCIDO P-2: GET /api/profiles/user/{id} devuelve el usuario completo con su hash")
    void perfilConHash() throws Exception {
        Profile profile = new Profile("pr-1", "300", null);
        profile.setUser(user);
        when(profileService.findProfileByUser("u-1")).thenReturn(ApiResponse.success(profile, "Perfil encontrado"));

        mockMvc.perform(get("/api/profiles/user/u-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.password").value(HASH));
    }

    @Test
    @DisplayName("BUG CONOCIDO P-2: GET /api/user-role/user/{id} devuelve el usuario con su hash")
    void asignacionConHash() throws Exception {
        when(userRoleService.getRolesByUser("u-1"))
                .thenReturn(ApiResponse.success(List.of(new UserRole(user, new Role("r-1", "patient", ""))), "ok"));

        mockMvc.perform(get("/api/user-role/user/u-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].user.password").value(HASH));
    }

    @Test
    @DisplayName("BUG CONOCIDO S-9 y P-2: GET /api/sessions devuelve token, código 2FA y el hash del usuario")
    void sesionesConSecretos() throws Exception {
        Session session = new Session("s-1", "jwt-secreto", new Date(), "001234", user);
        when(sessionService.find()).thenReturn(ApiResponse.success(List.of(session), "Sesiones obtenidas correctamente"));

        mockMvc.perform(get("/api/sessions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].token").value("jwt-secreto"))
                .andExpect(jsonPath("$.data[0].code2FA").value("001234"))
                .andExpect(jsonPath("$.data[0].user.password").value(HASH));
    }
}
