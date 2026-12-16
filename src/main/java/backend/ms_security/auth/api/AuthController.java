package backend.ms_security.auth.api;

import backend.ms_security.auth.api.dto.OAuthRegisterRequest;
import backend.ms_security.auth.api.dto.OAuthRegistrationRequired;
import backend.ms_security.auth.api.dto.RegisterRequest;
import backend.ms_security.auth.api.dto.SessionResponse;
import backend.ms_security.auth.application.Login;
import backend.ms_security.auth.application.LoginOAuth;
import backend.ms_security.auth.application.OAuthLoginResult;
import backend.ms_security.auth.application.RegisterOAuth;
import backend.ms_security.auth.application.Logout;
import backend.ms_security.auth.application.RegisterUser;
import backend.ms_security.auth.application.ResetPassword;
import backend.ms_security.auth.application.VerifySecondFactor;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.shared.api.ApiResponse;
import backend.ms_security.shared.api.BearerToken;
import jakarta.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@CrossOrigin
@RequestMapping("/api/public/security")
public class AuthController {

    private final RegisterUser registerUser;
    private final Login login;
    private final LoginOAuth loginOAuth;
    private final RegisterOAuth registerOAuth;
    private final VerifySecondFactor verifySecondFactor;
    private final ResetPassword resetPassword;
    private final Logout logout;

    public AuthController(RegisterUser registerUser,
            Login login,
            LoginOAuth loginOAuth,
            RegisterOAuth registerOAuth,
            VerifySecondFactor verifySecondFactor,
            ResetPassword resetPassword,
            Logout logout) {
        this.registerUser = registerUser;
        this.login = login;
        this.loginOAuth = loginOAuth;
        this.registerOAuth = registerOAuth;
        this.verifySecondFactor = verifySecondFactor;
        this.resetPassword = resetPassword;
        this.logout = logout;
    }

    // REGISTER CON ASIGNACION DE ROLE POR DEFECTO
    @PostMapping("register")
    public ResponseEntity<ApiResponse<SessionResponse>> registerWithDefaultRole(@RequestBody RegisterRequest registerRequest) {
        // registerRequest.getDefaultRoleId() se acepta por compatibilidad con el front, pero se ignora (ADR-014, S-1).
        // Los errores (InvalidRequestException) responden 400 en el GlobalExceptionHandler.
        Session session = this.registerUser.register(registerRequest.getUser(), registerRequest.getPatient());
        return ResponseEntity.ok(ApiResponse.success(SessionResponse.from(session), "Usuario registrado correctamente con role por defecto"));
    }

    // LOGOUT (ADR-015, S-16): cierra la sesión del token de la cabecera; el cuerpo ({id}) se acepta y se ignora.
    @PutMapping("logout")
    public ResponseEntity<ApiResponse<Void>> logout(HttpServletRequest request) {
        String token = BearerToken.from(request);
        if (token == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ApiResponse.error("Token de autorización faltante"));
        }
        if (!this.logout.logout(token)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ApiResponse.error("Token inválido o sesión ya cerrada"));
        }
        return ResponseEntity.ok(ApiResponse.success("Sesión cerrada correctamente"));
    }

    // LOGIN MANUAL
    @PostMapping("login")
    public ResponseEntity<ApiResponse<SessionResponse>> login(@RequestBody HashMap<String, String> body) {

        Optional<Session> session = this.login.login(body.get("email"), body.get("password"), body.get("captchaToken"));

        return respond(session, "Inicio de sesión exitoso", "Credenciales inválidas");
    }

    // LOGIN CON GOOGLE, GITHUB O MICROSOFT: 200 con la sesión, 202 si falta completar el registro (ADR-027), 401 si el
    // proveedor no acepta el token. Cada ruta conserva su mensaje.
    @PostMapping("login/oauth/google")
    public ResponseEntity<? extends ApiResponse<?>> loginGoogle(@RequestBody HashMap<String, String> body) {
        return respondOAuth(this.loginOAuth.login(body.get("idToken")),
                "Inicio de sesión con Google exitoso", "No fue posible autenticar con Google");
    }

    @PostMapping("login/oauth/github")
    public ResponseEntity<? extends ApiResponse<?>> loginGithub(@RequestBody HashMap<String, String> body) {
        return respondOAuth(this.loginOAuth.login(body.get("idToken")),
                "Inicio de sesión con GitHub exitoso", "No fue posible autenticar con GitHub");
    }

    @PostMapping("login/oauth/microsoft")
    public ResponseEntity<? extends ApiResponse<?>> loginMicrosoft(@RequestBody HashMap<String, String> body) {
        return respondOAuth(this.loginOAuth.login(body.get("idToken")),
                "Inicio de sesión con Microsoft exitoso", "No fue posible autenticar con Microsoft");
    }

    // COMPLETAR EL REGISTRO DE QUIEN ENTRÓ CON UN PROVEEDOR (ADR-027): 201 con la sesión, 401 si el token no sirve;
    // 400 y 503 los responde el GlobalExceptionHandler, como en el registro público.
    @PostMapping({"register/oauth/google", "register/oauth/github", "register/oauth/microsoft"})
    public ResponseEntity<ApiResponse<SessionResponse>> registerOAuth(@RequestBody OAuthRegisterRequest request) {
        return this.registerOAuth.register(request.idToken(), request.patient())
                .map(s -> ResponseEntity.status(HttpStatus.CREATED)
                        .body(ApiResponse.success(SessionResponse.from(s), "Registro completado")))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(ApiResponse.error("El token del proveedor no es válido o venció. Inicia sesión de nuevo")));
    }

    // RESET PASSWORD
    @PostMapping("reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(
            @RequestBody HashMap<String, String> body) {

        String email = body.get("email");

        this.resetPassword.request(email);

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Si tu correo está registrado, recibirás las instrucciones en breve."
                )
        );
    }

    // TEMPORAL SESSION
    @PostMapping("get-temporal-session")
    public ResponseEntity<ApiResponse<SessionResponse>> getTemporalSession(
            @RequestBody HashMap<String, String> body) {

        String token = body.get("token");

        return respond(this.resetPassword.openTemporalSession(token), "Sesión temporal válida", "Token inválido o expirado");
    }

    // VALIDATE 2FA
    @PutMapping("validateCode2FA")
    public ResponseEntity<ApiResponse<SessionResponse>> validateCode2FA(
            @RequestBody HashMap<String, String> body) {

        String code2FA = body.get("code2FA");
        String sessionId = body.get("sessionId");

        return respond(this.verifySecondFactor.verify(code2FA, sessionId), "Código 2FA válido", "Código 2FA inválido");
    }

    private static ResponseEntity<? extends ApiResponse<?>> respondOAuth(OAuthLoginResult result, String success, String failure) {
        if (result instanceof OAuthLoginResult.SignedIn signedIn) {
            return ResponseEntity.ok(ApiResponse.success(SessionResponse.from(signedIn.session()), success));
        }
        if (result instanceof OAuthLoginResult.RegistrationRequired pending) {
            return ResponseEntity.status(HttpStatus.ACCEPTED)
                    .body(ApiResponse.success(new OAuthRegistrationRequired(pending.email(), pending.name()), "Completa tu registro"));
        }
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ApiResponse.<Void>error(failure));
    }

    /** 200 con la sesión (el usuario sin contraseña, ADR-009), o 401 con el mensaje de error: el mismo par de respuestas en todas las rutas de login. */
    private static ResponseEntity<ApiResponse<SessionResponse>> respond(Optional<Session> session, String success, String failure) {
        return session
                .map(s -> ResponseEntity.ok(ApiResponse.success(SessionResponse.from(s), success)))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ApiResponse.error(failure)));
    }
}
