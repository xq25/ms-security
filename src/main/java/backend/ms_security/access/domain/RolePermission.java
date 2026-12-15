package backend.ms_security.access.domain;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.DBRef;
import org.springframework.data.mongodb.core.mapping.Document;

@Data
@Document(collection = "rolePermission") // Colección fija: renombrar la clase no la cambia (ADR-002)
public class RolePermission {
    @Id
    private String id;

    @DBRef
    private Role role;

    @DBRef
    private Permission permission;

    public RolePermission() {
    }

    public RolePermission(Role role, Permission permission) {
        this.role = role;
        this.permission = permission;
    }
}
