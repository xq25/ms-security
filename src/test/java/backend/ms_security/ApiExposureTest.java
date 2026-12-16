package backend.ms_security;

import backend.ms_security.access.api.UserRoleController;
import backend.ms_security.access.application.UserRoleService;
import backend.ms_security.access.domain.Role;
import backend.ms_security.access.domain.UserRole;
import backend.ms_security.auth.api.AuthController;
import backend.ms_security.auth.api.SessionController;
import backend.ms_security.auth.application.Login;
import backend.ms_security.auth.application.LoginOAuth;
import backend.ms_security.auth.application.RegisterOAuth;
import backend.ms_security.auth.application.Logout;
import backend.ms_security.auth.application.RegisterUser;
import backend.ms_security.auth.application.ResetPassword;
import backend.ms_security.auth.application.SessionService;
import backend.ms_security.auth.application.VerifySecondFactor;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.integration.api.InternalController;
import backend.ms_security.integration.application.InternalService;
import backend.ms_security.user.api.ProfileController;
import backend.ms_security.user.api.UserController;
import backend.ms_security.user.application.ProfileService;
import backend.ms_security.user.application.UserService;
import backend.ms_security.user.domain.Profile;
import backend.ms_security.user.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Date;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Qué datos sensibles salen en el JSON de la API. Usa los controladores reales y la serialización de Spring MVC.
 * P-2 corregido (ADR-009): ninguna respuesta lleva la contraseña. S-9 corregido (ADR-015): /api/sessions, sin token ni código 2FA.
 */
class ApiExposureTest {

    private static final String HASH = "8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92";
    private static final String SECRET = "secreto-de-prueba";

    private UserService userService;
    private SessionService sessionService;
    private ProfileService profileService;
    private UserRoleService userRoleService;
    private RegisterUser registerUser;
    private VerifySecondFactor verifySecondFactor;
    private ResetPassword resetPassword;
    private InternalService internalService;
    private MockMvc mockMvc;
    private User user;
    private Session session;

    @BeforeEach
    void setUp() {
        userService = mock(UserService.class);
        sessionService = mock(SessionService.class);
        profileService = mock(ProfileService.class);
        userRoleService = mock(UserRoleService.class);
        registerUser = mock(RegisterUser.class);
        verifySecondFactor = mock(VerifySecondFactor.class);
        resetPassword = mock(ResetPassword.class);
        internalService = mock(InternalService.class);

        mockMvc = MockMvcBuilders.standaloneSetup(
                new UserController(userService),
                new SessionController(sessionService),
                new ProfileController(profileService),
                new UserRoleController(userRoleService),
                new AuthController(registerUser, mock(Login.class), mock(LoginOAuth.class), mock(RegisterOAuth.class), verifySecondFactor,
                        resetPassword, mock(Logout.class)),
                new InternalController(internalService, SECRET)).build();
        user = new User("u-1", "Ana", "ana@test.local", HASH);
        session = new Session("s-1", "jwt-secreto", new Date(), "001234", user);
    }

    private void assertSinContrasena(RequestBuilder request) throws Exception {
        String body = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertFalse(body.contains("password"), body);
        assertFalse(body.contains(HASH), body);
    }

    @Test
    @DisplayName("P-2 corregido: GET /api/users/{id} devuelve id, nombre y correo, sin la contraseña")
    void usuario() throws Exception {
        when(userService.findById("u-1")).thenReturn(user);

        mockMvc.perform(get("/api/users/u-1"))
                .andExpect(jsonPath("$.data.id").value("u-1"))
                .andExpect(jsonPath("$.data.name").value("Ana"))
                .andExpect(jsonPath("$.data.email").value("ana@test.local"))
                .andExpect(jsonPath("$.data.password").doesNotExist());
        assertSinContrasena(get("/api/users/u-1"));
    }

    @Test
    @DisplayName("P-2 corregido: el perfil lleva el usuario anidado (id, nombre, correo), sin la contraseña")
    void perfil() throws Exception {
        Profile profile = new Profile("pr-1", "300", null);
        profile.setUser(user);
        when(profileService.findProfileByUser("u-1")).thenReturn(profile);

        mockMvc.perform(get("/api/profiles/user/u-1"))
                .andExpect(jsonPath("$.data.id").value("pr-1"))
                .andExpect(jsonPath("$.data.phone").value("300"))
                .andExpect(jsonPath("$.data.user.id").value("u-1"))
                .andExpect(jsonPath("$.data.user.name").value("Ana"));
        assertSinContrasena(get("/api/profiles/user/u-1"));
    }

    @Test
    @DisplayName("P-2 corregido: GET /api/user-role/user/{id} lleva el usuario sin la contraseña y el rol")
    void asignacion() throws Exception {
        when(userRoleService.getRolesByUser("u-1"))
                .thenReturn(List.of(new UserRole(user, new Role("r-1", "patient", ""))));

        mockMvc.perform(get("/api/user-role/user/u-1"))
                .andExpect(jsonPath("$.data[0].user.id").value("u-1"))
                .andExpect(jsonPath("$.data[0].role.name").value("patient"));
        assertSinContrasena(get("/api/user-role/user/u-1"));
    }

    @Test
    @DisplayName("S-9 corregido: GET /api/sessions sin token ni código 2FA (ni contraseña)")
    void sesiones() throws Exception {
        when(sessionService.find()).thenReturn(List.of(session));
        when(sessionService.findById("s-1")).thenReturn(session);

        mockMvc.perform(get("/api/sessions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value("s-1"))
                .andExpect(jsonPath("$.data[0].token").doesNotExist())
                .andExpect(jsonPath("$.data[0].code2FA").doesNotExist())
                .andExpect(jsonPath("$.data[0].active").value(true))
                .andExpect(jsonPath("$.data[0].user.email").value("ana@test.local"));
        mockMvc.perform(get("/api/sessions/s-1"))
                .andExpect(jsonPath("$.data.token").doesNotExist())
                .andExpect(jsonPath("$.data.code2FA").doesNotExist());
        assertSinContrasena(get("/api/sessions"));
    }

    @Test
    @DisplayName("P-2 corregido: las sesiones de validateCode2FA, get-temporal-session y register no llevan la contraseña")
    void sesionesDeAuth() throws Exception {
        when(verifySecondFactor.verify("001234", "s-1")).thenReturn(Optional.of(session));
        when(resetPassword.openTemporalSession("reset-token")).thenReturn(Optional.of(session));
        when(registerUser.register(any(User.class), any())).thenReturn(session);

        assertSinContrasena(put("/api/public/security/validateCode2FA").contentType(MediaType.APPLICATION_JSON)
                .content("{\"code2FA\":\"001234\",\"sessionId\":\"s-1\"}"));
        assertSinContrasena(post("/api/public/security/get-temporal-session").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"reset-token\"}"));
        assertSinContrasena(post("/api/public/security/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"user\":{\"name\":\"Ana\",\"email\":\"ana@test.local\",\"password\":\"Clave123\"}}"));
    }

    @Test
    @DisplayName("P-2 corregido: las rutas de integración devuelven la entidad, pero sin la contraseña (WRITE_ONLY)")
    void integracion() throws Exception {
        when(internalService.findUserByEmail("ana@test.local")).thenReturn(Optional.of(user));
        when(internalService.assignDefaultRole("u-1", "doctor")).thenReturn(new UserRole(user, new Role("r-2", "doctor", "")));

        assertSinContrasena(get("/getway/security/api/user/email/ana@test.local").header("secretKey", SECRET));
        assertSinContrasena(post("/getway/security/api/u-1/assign-role/doctor").header("secretKey", SECRET));
    }
}
