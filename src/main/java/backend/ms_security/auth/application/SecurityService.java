package backend.ms_security.auth.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import backend.ms_security.access.application.AuthorizationDecision;
import backend.ms_security.access.application.AuthorizationResult;
import backend.ms_security.access.application.RoleService;
import backend.ms_security.access.application.UserRoleService;
import backend.ms_security.access.application.ValidationResult;
import backend.ms_security.access.application.ValidatorsService;
import backend.ms_security.access.domain.Permission;
import backend.ms_security.access.domain.Role;
import backend.ms_security.auth.domain.Session;
import backend.ms_security.auth.application.port.out.CaptchaVerifier;
import backend.ms_security.auth.application.port.out.ExternalIdentity;
import backend.ms_security.auth.application.port.out.ExternalIdentityVerifier;
import backend.ms_security.auth.application.port.out.NotificationSender;
import backend.ms_security.auth.application.port.out.PasswordHasher;
import backend.ms_security.auth.application.port.out.SecondFactorCodeGenerator;
import backend.ms_security.auth.application.port.out.TokenIssuer;
import backend.ms_security.auth.application.port.out.TokenVerifier;
import backend.ms_security.shared.api.ApiResponse;
import backend.ms_security.shared.domain.exception.DomainException;
import backend.ms_security.shared.domain.exception.NotFoundException;
import backend.ms_security.user.application.ProfileService;
import backend.ms_security.user.application.UserService;
import backend.ms_security.user.domain.Profile;
import backend.ms_security.user.domain.User;
import java.util.Date;
import java.util.function.Supplier;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class SecurityService {

    private static final Logger log = LoggerFactory.getLogger(SecurityService.class);

    private final UserService theUserService;

    private final PasswordHasher passwordHasher;

    private final TokenIssuer tokenIssuer;

    private final TokenVerifier tokenVerifier;

    private final SecondFactorCodeGenerator codeGenerator;

    private final SessionService theSessionService;

    private final ExternalIdentityVerifier identityVerifier;

    private final CaptchaVerifier captchaVerifier;

    private final ProfileService theProfileService;

    private final NotificationSender notificationSender;

    private final ValidatorsService theValidatorService;

    private final UserRoleService theUserRoleService;

    private final RoleService theRoleService;

    private final Long RESET_TOKEN_EXPIRATION;

    // Rol que recibe todo usuario registrado por la ruta pública (ADR-014, S-1).
    private final String DEFAULT_PATIENT_ROLE_ID;

    public SecurityService(UserService theUserService,
            PasswordHasher passwordHasher,
            TokenIssuer tokenIssuer,
            TokenVerifier tokenVerifier,
            SecondFactorCodeGenerator codeGenerator,
            SessionService theSessionService,
            ExternalIdentityVerifier identityVerifier,
            CaptchaVerifier captchaVerifier,
            ProfileService theProfileService,
            NotificationSender notificationSender,
            ValidatorsService theValidatorService,
            UserRoleService theUserRoleService,
            RoleService theRoleService,
            @Value("${rest.expiration}") Long RESET_TOKEN_EXPIRATION,
            @Value("${default.role.patient}") String DEFAULT_PATIENT_ROLE_ID) {
        this.theUserService = theUserService;
        this.passwordHasher = passwordHasher;
        this.tokenIssuer = tokenIssuer;
        this.tokenVerifier = tokenVerifier;
        this.codeGenerator = codeGenerator;
        this.theSessionService = theSessionService;
        this.identityVerifier = identityVerifier;
        this.captchaVerifier = captchaVerifier;
        this.theProfileService = theProfileService;
        this.notificationSender = notificationSender;
        this.theValidatorService = theValidatorService;
        this.theUserRoleService = theUserRoleService;
        this.theRoleService = theRoleService;
        this.RESET_TOKEN_EXPIRATION = RESET_TOKEN_EXPIRATION;
        this.DEFAULT_PATIENT_ROLE_ID = DEFAULT_PATIENT_ROLE_ID;
    }

    // Register With DefaultRole: el rol lo decide el servidor, nunca el cliente (ADR-014, S-1).
    public ApiResponse<Session> register(User newUser) {
        String defaultRoleId = DEFAULT_PATIENT_ROLE_ID;
        User theActualUser = orNull(() -> this.theUserService.findByEmail(newUser.getEmail()));

        // Validamos que el rol por defecto sea válido
        Role role = orNull(() -> this.theRoleService.findById(defaultRoleId));
        if (role == null) {
            return ApiResponse.error("No se encontró el rol por defecto con ID: " + defaultRoleId);
        }

        // Usuario no existente en el sistema
        if (theActualUser == null) {
            // Creamos el nuevo usuario en nuestro sistema.
            theActualUser = this.theUserService.create(newUser);

            // Asiganamos el rol por defecto a este nuevo usuario
            try {
                this.theUserRoleService.addUserRole(theActualUser.getId(), defaultRoleId);
            } catch (DomainException e) {
                return ApiResponse.error("Usuario registrado pero no se pudo asignar el rol por defecto: " + e.getMessage());
            }

            // Creamos y asignamos un perfil por defecto al usuario
            Profile newProfile = this.theProfileService.create(new Profile());
            final String newUserId = theActualUser.getId();
            ignoreNotFound(() -> this.theUserService.addProfile(newUserId, newProfile.getId()));

            // Construimos la Session del usuario nuevo
            String token    = tokenIssuer.issue(theActualUser);
            Date expiryDate = tokenVerifier.expirationOf(token).orElse(null);

            Session emptySession = theSessionService.create(new Session(token, expiryDate));
            ignoreNotFound(() -> theUserService.addSession(newUserId, emptySession.getId()));
            Session theActualSession = orNull(() -> theSessionService.findById(emptySession.getId()));

            // Enviamos el mensaje de bienvenida a el aplicativo
            String body = "Hola " + newUser.getName() + ",\n\n"
                    + "Gracias por registrarte en nuestra plataforma.\n"
                    + "El equipo de MS Security";
            notificationSender.send(newUser.getEmail(), body);
            return ApiResponse.success(theActualSession, "Usuario registrado correctamente con role por defecto");
        }
        return ApiResponse.error("El correo ya está registrado");

    }

    // LOGOUT
    public boolean logout(String current_session_id) {
        return this.theSessionService.invalidateSession(current_session_id);
    }

    // LOGIN MANUAL
    public Session login(User theNewUser, String captchaToken) {
        String token;
        Date expiryDate;
        Session actualSession;
        String code2FA;
        Session session2FA = null;

        if (!captchaVerifier.verify(captchaToken)) {
            log.warn("Captcha inválido o score bajo");
            return null;
        }

        User theActualUser = orNull(() -> this.theUserService.findByEmail(theNewUser.getEmail()));
        if (theActualUser != null &&
                passwordHasher.matches(theNewUser.getPassword(), theActualUser.getPassword())) {

            token = tokenIssuer.issue(theActualUser);
            expiryDate = tokenVerifier.expirationOf(token).orElse(null);
            code2FA = codeGenerator.generate();

            Session emptySession = theSessionService.create(new Session(token, expiryDate, code2FA));

            ignoreNotFound(() -> theUserService.addSession(theActualUser.getId(), emptySession.getId()));
            actualSession = orNull(() -> theSessionService.findById(emptySession.getId()));

            session2FA = new Session(actualSession.getId());

            String body = "Hola " + theActualUser.getName() + ",\n\n"
                    + "Tu código de autenticación de dos factores es: " + code2FA + "\n"
                    + "⚠️ Este código expira en 5 minutos.\n\n"
                    + "Si no solicitaste esto, ignora este mensaje.\n\n"
                    + "El equipo de MS Security";
            notificationSender.send(theActualUser.getEmail(), body);

        }
        return session2FA;
    }

    // FUNCION GENERICA DE AUTENTICACION CON TERCEROS
    private Session loginOAuth(String idToken) {
        ExternalIdentity identity = identityVerifier.verify(idToken).orElse(null);
        if (identity == null) return null;

        String email = identity.email();
        String name  = identity.name();

        User theActualUser = orNull(() -> theUserService.findByEmail(email));

        if (theActualUser == null) {
            User newUser = new User();
            newUser.setEmail(email);
            newUser.setName(name != null ? name : email);
            newUser.setPassword("OAUTH_USER");
            theActualUser = theUserService.create(newUser);

            Profile newProfile = this.theProfileService.create(new Profile());
            final String newUserId = theActualUser.getId();
            ignoreNotFound(() -> this.theUserService.addProfile(newUserId, newProfile.getId()));
        }

        String token    = tokenIssuer.issue(theActualUser);
        Date expiryDate = tokenVerifier.expirationOf(token).orElse(null);

        Session emptySession = theSessionService.create(new Session(token, expiryDate));
        final String userId = theActualUser.getId();
        ignoreNotFound(() -> theUserService.addSession(userId, emptySession.getId()));

        return orNull(() -> theSessionService.findById(emptySession.getId()));
    }

    public Session loginOAuthGoogle(String idToken) {
        return this.loginOAuth(idToken);
    }

    public Session loginOAuthGithub(String idToken) {
        return this.loginOAuth(idToken);
    }

    public Session loginOAuthMicrosoft(String idToken) {
        return this.loginOAuth(idToken);
    }

    public void resetPassword(String email) {
        User theUser = orNull(() -> this.theUserService.findByEmail(email));

        if (theUser != null) {
            String resetToken = tokenIssuer.issueTemporal(theUser, RESET_TOKEN_EXPIRATION);
            String resetLink  = "http://localhost:4200/reset-password?token=" + resetToken;

            String body = "Hola " + theUser.getName() + ",\n\n"
                    + "Recibimos una solicitud para restablecer tu contraseña.\n"
                    + "Haz clic en el siguiente enlace para continuar:\n\n"
                    + resetLink + "\n\n"
                    + "⚠️ Este enlace expira en 5 minutos.\n\n"
                    + "Si no solicitaste esto, ignora este mensaje.\n\n"
                    + "El equipo de MS Security";

            notificationSender.send(email, body);
        }
    }

    public Session getTemporalSession(String token) {
        User theTemporalUser = this.tokenVerifier.userFrom(token).orElse(null);
        if (theTemporalUser == null) return null;

        Date expiryDate = this.tokenVerifier.expirationOf(token).orElse(null);

        if (this.theSessionService.isTokenAlreadyUsed(token)) {
            log.warn("Token ya utilizado, acceso denegado");
            return null;
        }

        Session emptySession = theSessionService.create(new Session(token, expiryDate));
        ignoreNotFound(() -> theUserService.addSession(theTemporalUser.getId(), emptySession.getId()));

        return orNull(() -> theSessionService.findById(emptySession.getId()));
    }

    public Session validatecode2FA(String code2FA, String sessionId) {
        Session theSession = orNull(() -> this.theSessionService.findById(sessionId));

        if (theSession != null && theSession.getCode2FA() != null && theSession.getCode2FA().equals(code2FA)) {
            theSession.setActive(true);
            return orNull(() -> this.theSessionService.update(sessionId, theSession));
        }
        return null;
    }

    public ApiResponse<Boolean> permissionsValidation(final HttpServletRequest request, Permission permissionData) {
        ValidationResult result = this.theValidatorService.validationRolePermission(request, permissionData.getUrl(), permissionData.getMethodValue());

        if (result == ValidationResult.PERMISSION_DENIED){
            return ApiResponse.success(false, "Permiso denegado");
        } else if (result == ValidationResult.INVALID_TOKEN) {
            return ApiResponse.success(false,"Token inválido o usuario no encontrado");
        }else {
            return ApiResponse.success(true, "Permiso concedido");
        }
    }

    // AUTHORIZE (ADR-014): misma regla que permissionsValidation, pero informa quién hace la petición.
    public ApiResponse<AuthorizationResult> authorize(final HttpServletRequest request, Permission permissionData) {
        AuthorizationDecision decision = this.theValidatorService.evaluateRolePermission(request, permissionData.getUrl(), permissionData.getMethodValue());
        String userId = decision.getUser() != null ? decision.getUser().getId() : null;
        AuthorizationResult data = new AuthorizationResult(
                decision.getResult() == ValidationResult.SUCCESS,
                userId,
                decision.getRoleNames()
        );

        if (decision.getResult() == ValidationResult.PERMISSION_DENIED) {
            return ApiResponse.success(data, "Permiso denegado");
        } else if (decision.getResult() == ValidationResult.INVALID_TOKEN) {
            return ApiResponse.success(data, "Token inválido o usuario no encontrado");
        } else {
            return ApiResponse.success(data, "Permiso concedido");
        }
    }

    // Temporal (fase 2, hasta dividir SecurityService en la fase 3): los servicios CRUD ahora lanzan
    // NotFoundException. Aquí se conserva el comportamiento anterior, en el que "no encontrado"
    // devolvía null (orNull) o se ignoraba (ignoreNotFound).
    private static <T> T orNull(Supplier<T> lookup) {
        try {
            return lookup.get();
        } catch (NotFoundException e) {
            return null;
        }
    }

    private static void ignoreNotFound(Runnable action) {
        try {
            action.run();
        } catch (NotFoundException e) {
            // Antes el error quedaba en un ApiResponse que nadie leía.
        }
    }
}
