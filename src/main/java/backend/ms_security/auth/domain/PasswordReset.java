package backend.ms_security.auth.domain;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.Date;

/**
 * El enlace de recuperar contraseña vigente de un usuario (ADR-025). Uno por usuario: el id es el del usuario, así
 * que pedir otro enlace reemplaza al anterior. Se borra al abrirlo, al cambiar la contraseña o al borrar el usuario;
 * el índice TTL reset_vencido (docker/init) borra los vencidos.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "password_reset") // Colección fija (ADR-002)
public class PasswordReset {
    @Id
    private String userId;
    /** jti del token del enlace. */
    private String resetId;
    private Date expiration;
}
