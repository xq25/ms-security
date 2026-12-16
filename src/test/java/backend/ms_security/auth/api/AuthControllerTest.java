package backend.ms_security.auth.api;

import backend.ms_security.auth.application.Login;
import backend.ms_security.auth.application.LoginOAuth;
import backend.ms_security.auth.application.OAuthLoginResult;
import backend.ms_security.auth.application.RegisterOAuth;
import backend.ms_security.auth.application.Logout;
import backend.ms_security.auth.application.RegisterUser;
import backend.ms_security.auth.application.ResetPassword;
import backend.ms_security.auth.application.VerifySecondFactor;
import backend.ms_security.shared.domain.exception.UnauthorizedException;
import backend.ms_security.auth.domain.PatientData;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.shared.api.GlobalExceptionHandler;
import backend.ms_security.shared.domain.exception.ExternalServiceException;
import backend.ms_security.shared.domain.exception.InvalidRequestException;
import backend.ms_security.user.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Contrato HTTP de /api/public/security/** (rutas, códigos y mensajes). Controlador real; casos de uso simulados.
 * Antes: SecurityControllerRegisterTest.
 */
class AuthControllerTest {

    private RegisterUser registerUser;
    private Login login;
    private LoginOAuth loginOAuth;
    private RegisterOAuth registerOAuth;
    private VerifySecondFactor verifySecondFactor;
    private ResetPassword resetPassword;
    private Logout logout;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        registerUser = mock(RegisterUser.class);
        login = mock(Login.class);
        loginOAuth = mock(LoginOAuth.class);
        registerOAuth = mock(RegisterOAuth.class);
        verifySecondFactor = mock(VerifySecondFactor.class);
        resetPassword = mock(ResetPassword.class);
        logout = mock(Logout.class);
        AuthController controller = new AuthController(registerUser, login, loginOAuth, registerOAuth, verifySecondFactor, resetPassword, logout);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    @DisplayName("register, S-1 y ADR-016: pasa el usuario y el paciente; el defaultRoleId del cliente se acepta pero se ignora")
    void registerIgnoraElRolDelCliente() throws Exception {
        when(registerUser.register(any(User.class), any())).thenReturn(new Session());

        mockMvc.perform(post("/api/public/security/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"user\":{\"name\":\"Ana\",\"email\":\"ana@test.local\",\"password\":\"Clave123\"},"
                                + "\"patient\":{\"document\":\"CC10203040\",\"dob\":\"2000-01-31\",\"sex\":\"F\"},"
                                + "\"defaultRoleId\":\"id-del-rol-admin\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Usuario registrado correctamente con role por defecto"));

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        ArgumentCaptor<PatientData> patient = ArgumentCaptor.forClass(PatientData.class);
        verify(registerUser).register(captor.capture(), patient.capture());
        assertEquals("ana@test.local", captor.getValue().getEmail());
        assertEquals(new PatientData("CC10203040", "2000-01-31", "F"), patient.getValue());
        verifyNoMoreInteractions(registerUser);
    }

    @Test
    @DisplayName("register: si falla responde 400 con el mensaje del caso de uso")
    void registerFallo() throws Exception {
        when(registerUser.register(any(User.class), any())).thenThrow(new InvalidRequestException("El correo ya está registrado"));

        mockMvc.perform(post("/api/public/security/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"user\":{\"name\":\"Ana\",\"email\":\"ana@test.local\",\"password\":\"Clave123\"}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("El correo ya está registrado"));
    }

    @Test
    @DisplayName("ADR-019: sin cuerpo o con JSON roto responde 400 con ApiResponse, no con el cuerpo de Spring")
    void cuerpoIlegible() throws Exception {
        mockMvc.perform(post("/api/public/security/login").contentType(MediaType.APPLICATION_JSON).content("{roto"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("El cuerpo de la petición no es válido"));
        verifyNoInteractions(login);
    }

    @Test
    @DisplayName("S-16: logout cierra la sesión del token de la cabecera; el id del cuerpo se ignora")
    void logoutConToken() throws Exception {
        when(logout.logout("jwt-luis")).thenReturn(true);

        mockMvc.perform(put("/api/public/security/logout").header("Authorization", "Bearer jwt-luis")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"id\":\"sesion-de-ana\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Sesión cerrada correctamente"));
        verify(logout).logout("jwt-luis");
    }

    @Test
    @DisplayName("S-16: sin token responde 401 y no cierra nada, aunque llegue el id de una sesión")
    void logoutSinToken() throws Exception {
        mockMvc.perform(put("/api/public/security/logout").contentType(MediaType.APPLICATION_JSON).content("{\"id\":\"s-1\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Token de autorización faltante"));
        verifyNoInteractions(logout);
    }

    @Test
    @DisplayName("S-16: token inválido o sesión ya cerrada responde 401")
    void logoutTokenInvalido() throws Exception {
        when(logout.logout("viejo")).thenReturn(false);

        mockMvc.perform(put("/api/public/security/logout").header("Authorization", "Bearer viejo"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Token inválido o sesión ya cerrada"));
    }

    @Test
    @DisplayName("login: 200 con la sesión pendiente; pasa correo, contraseña y captcha")
    void loginCorrecto() throws Exception {
        when(login.login("ana@test.local", "Clave123", "captcha")).thenReturn(Optional.of(new Session("s-1")));

        mockMvc.perform(post("/api/public/security/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ana@test.local\",\"password\":\"Clave123\",\"captchaToken\":\"captcha\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Inicio de sesión exitoso"))
                .andExpect(jsonPath("$.data.id").value("s-1"));
    }

    @Test
    @DisplayName("login: 401 \"Credenciales inválidas\" si no hay sesión")
    void loginFallido() throws Exception {
        when(login.login(any(), any(), any())).thenReturn(Optional.empty());

        mockMvc.perform(post("/api/public/security/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ana@test.local\",\"password\":\"x\",\"captchaToken\":\"c\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Credenciales inválidas"));
    }

    @Test
    @DisplayName("login, ADR-007: si un servicio externo no responde, 503 con ApiResponse de error")
    void loginServicioNoDisponible() throws Exception {
        when(login.login(any(), any(), any()))
                .thenThrow(new ExternalServiceException("No fue posible enviar el código de verificación. Intenta más tarde."));

        mockMvc.perform(post("/api/public/security/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ana@test.local\",\"password\":\"x\",\"captchaToken\":\"c\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("No fue posible enviar el código de verificación. Intenta más tarde."));
    }

    @Test
    @DisplayName("login/oauth/{proveedor}: cada ruta conserva su mensaje")
    void oauthMensajesPorProveedor() throws Exception {
        when(loginOAuth.login("id-token")).thenReturn(new OAuthLoginResult.SignedIn(new Session("s-1")));
        when(loginOAuth.login("malo")).thenReturn(new OAuthLoginResult.Rejected());

        mockMvc.perform(post("/api/public/security/login/oauth/google").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"id-token\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Inicio de sesión con Google exitoso"));
        mockMvc.perform(post("/api/public/security/login/oauth/github").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"malo\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("No fue posible autenticar con GitHub"));
        mockMvc.perform(post("/api/public/security/login/oauth/microsoft").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"malo\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("No fue posible autenticar con Microsoft"));
    }

    @Test
    @DisplayName("ADR-027: login/oauth responde 202 sin sesión cuando falta completar el registro")
    void oauthRegistroPendiente() throws Exception {
        when(loginOAuth.login("id-token")).thenReturn(new OAuthLoginResult.RegistrationRequired("ana@test.local", "Ana"));

        mockMvc.perform(post("/api/public/security/login/oauth/google").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"id-token\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Completa tu registro"))
                .andExpect(jsonPath("$.data.registrationRequired").value(true))
                .andExpect(jsonPath("$.data.email").value("ana@test.local"))
                .andExpect(jsonPath("$.data.name").value("Ana"))
                .andExpect(jsonPath("$.data.token").doesNotExist());
    }

    @Test
    @DisplayName("ADR-027: register/oauth/{proveedor} responde 201 con la sesión y pasa los datos del paciente")
    void registroOAuth() throws Exception {
        PatientData patient = new PatientData("CC10203040", "2000-01-31", "Female");
        when(registerOAuth.register("id-token", patient)).thenReturn(Optional.of(new Session("s-1")));

        for (String provider : new String[] {"google", "github", "microsoft"}) {
            mockMvc.perform(post("/api/public/security/register/oauth/" + provider).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"idToken\":\"id-token\",\"document\":\"CC10203040\",\"dob\":\"2000-01-31\",\"sex\":\"Female\"}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.message").value("Registro completado"))
                    .andExpect(jsonPath("$.data.id").value("s-1"));
        }
    }

    @Test
    @DisplayName("ADR-027: register/oauth responde 401 si el token del proveedor no sirve y 400 con el motivo del registro")
    void registroOAuthErrores() throws Exception {
        when(registerOAuth.register(org.mockito.ArgumentMatchers.eq("malo"), any())).thenReturn(Optional.empty());
        when(registerOAuth.register(org.mockito.ArgumentMatchers.eq("id-token"), any()))
                .thenThrow(new InvalidRequestException("El correo ya está registrado"));

        mockMvc.perform(post("/api/public/security/register/oauth/google").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"malo\",\"document\":\"CC10203040\",\"dob\":\"2000-01-31\",\"sex\":\"Female\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("El token del proveedor no es válido o venció. Inicia sesión de nuevo"));
        mockMvc.perform(post("/api/public/security/register/oauth/google").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"id-token\",\"document\":\"CC10203040\",\"dob\":\"2000-01-31\",\"sex\":\"Female\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("El correo ya está registrado"));
    }

    @Test
    @DisplayName("validateCode2FA: 401 \"Código 2FA inválido\" si el código no coincide")
    void codigo2FAInvalido() throws Exception {
        when(verifySecondFactor.verify("999999", "s-1")).thenReturn(Optional.empty());

        mockMvc.perform(put("/api/public/security/validateCode2FA").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code2FA\":\"999999\",\"sessionId\":\"s-1\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Código 2FA inválido"));
    }

    @Test
    @DisplayName("validateCode2FA: 401 con el mensaje del caso de uso si el código venció o se agotaron los intentos (S-4)")
    void codigo2FAVencidoOAgotado() throws Exception {
        when(verifySecondFactor.verify("123456", "s-1"))
                .thenThrow(new UnauthorizedException("El código 2FA expiró. Inicia sesión de nuevo."));
        when(verifySecondFactor.verify("000000", "s-1"))
                .thenThrow(new UnauthorizedException("Demasiados intentos. Inicia sesión de nuevo."));

        mockMvc.perform(put("/api/public/security/validateCode2FA").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code2FA\":\"123456\",\"sessionId\":\"s-1\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("El código 2FA expiró. Inicia sesión de nuevo."));
        mockMvc.perform(put("/api/public/security/validateCode2FA").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code2FA\":\"000000\",\"sessionId\":\"s-1\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Demasiados intentos. Inicia sesión de nuevo."));
    }

    @Test
    @DisplayName("reset-password: siempre 200 con el mismo mensaje, exista o no el correo")
    void resetSiempreIgual() throws Exception {
        mockMvc.perform(post("/api/public/security/reset-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nadie@test.local\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Si tu correo está registrado, recibirás las instrucciones en breve."));
        verify(resetPassword).request("nadie@test.local");
    }

    @Test
    @DisplayName("get-temporal-session: 401 \"Token inválido o expirado\" si no hay sesión")
    void sesionTemporalInvalida() throws Exception {
        when(resetPassword.openTemporalSession("malo")).thenReturn(Optional.empty());

        mockMvc.perform(post("/api/public/security/get-temporal-session").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"malo\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Token inválido o expirado"));
    }

}
