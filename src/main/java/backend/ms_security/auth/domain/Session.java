package backend.ms_security.auth.domain;

import backend.ms_security.user.domain.User;
import java.util.Date;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.DBRef;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.Data;

@Data
@Document(collection = "session") // Colección fija: renombrar la clase no la cambia (ADR-002)
public class Session {

    /** Alcance de la sesión que abre el enlace de recuperar contraseña (ADR-014, S-5). */
    public static final String PASSWORD_RESET_SCOPE = "password-reset";

    public boolean isPasswordReset() {
        return PASSWORD_RESET_SCOPE.equals(this.scope);
    }
    @Id
    private String id;
    private String token;
    private Date expiration;
    private String code2FA;
    /** Vencimiento del código 2FA (ADR-014, S-4); null si la sesión no espera código. */
    private Date code2FAExpiration;
    /** Códigos 2FA incorrectos recibidos para esta sesión (ADR-014, S-4). */
    private int failedAttempts;
    private boolean active;
    /** null: sesión completa. PASSWORD_RESET_SCOPE: solo sirve para cambiar la propia contraseña (ADR-014, S-5). */
    private String scope;
    /** Id de un solo uso (jti) del enlace de recuperar contraseña que abrió esta sesión (S-5). */
    private String resetTokenId;

    @DBRef
    private User user;

    public Session(){

    }

    public Session(String id){
        this.id = id;
        this.token = "NOT DEFINED";
        this.expiration = null;
        this.code2FA = "ON VALIDATION";
        this.active = false;
        this.user = null;
    }

    public Session(String id, String token, Date expiration, String code2FA, User user) {
        this.id = id;
        this.token = token;
        this.expiration = expiration;
        this.code2FA = code2FA;
        this.active = true;
        this.user = user;
    }

    public Session(String token, Date expiration) {
        this.token = token;
        this.expiration = expiration;
        this.code2FA = "NOT-FOUND";
        this.active = true;
    }

    public Session(String token, Date expiration, String code2FA) {
        this.token = token;
        this.expiration = expiration;
        this.code2FA = code2FA;
        this.active = false;
    }
}
