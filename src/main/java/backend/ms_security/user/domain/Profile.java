package backend.ms_security.user.domain;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.DBRef;
import org.springframework.data.mongodb.core.mapping.Document;

@Data
@Document(collection = "profile") // Colección fija: renombrar la clase no la cambia (ADR-002)
public class Profile {
    @Id
    private String id;
    private String phone;
    private String photo;

    @DBRef
    private User user;

    public Profile() {
    }

    public Profile(String id, String phone, String photo) {
        this.id = id;
        this.phone = phone;
        this.photo = photo;
    }

}
