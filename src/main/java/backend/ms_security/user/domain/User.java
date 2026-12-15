package backend.ms_security.user.domain;
/*Importaciones relacionadas con la base de datos*/
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Data // Nos ahorra la implementacion de Accesores y mutadores
@Document(collection = "user") // Colección fija: renombrar la clase no la cambia (ADR-002)
public class User {
    @Id // Define la primary key de la coleccion que se esta generando
    private String id;
    private String name;
    private String email;
    // Red de seguridad (ADR-009): se puede recibir en un cuerpo, pero nunca se escribe en una respuesta JSON,
    // aunque algún controlador (por ejemplo, el de integración) devuelva la entidad.
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String password;

    // Constructor vacio
    public User() {
    }

    // Constructor parametrizado
    public User(String id, String name, String email, String password) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.password = password;
    }

    public User(String email, String password) {
        this.email = email;
        this.password = password;
    }
}
