package backend.ms_security;

import backend.ms_security.access.domain.Role;
import backend.ms_security.user.domain.User;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;
import org.springframework.data.mongodb.core.convert.NoOpDbRefResolver;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Los documentos guardados llevan "_class" con el paquete actual (backend.ms_security.Models.*).
 * Al mover las clases (ADR-001, ADR-002) ese valor apunta a una clase que ya no existe.
 * Esta prueba fija que Spring Data ignora un "_class" que no puede cargar y usa el tipo pedido (ADR-005, punto 4).
 */
class MongoClassFieldCompatibilityTest {

    private static final String OLD_PACKAGE = "backend.ms_security.ModelsQueYaNoExiste.";

    private MappingMongoConverter converter;

    @BeforeEach
    void setUp() {
        MongoMappingContext context = new MongoMappingContext();
        context.afterPropertiesSet();
        converter = new MappingMongoConverter(NoOpDbRefResolver.INSTANCE, context);
        converter.afterPropertiesSet();
    }

    @Test
    @DisplayName("un User con _class de un paquete que no existe se lee igual")
    void userConClassViejo() {
        ObjectId id = new ObjectId();
        Document document = new Document("_id", id)
                .append("_class", OLD_PACKAGE + "User")
                .append("name", "Ana")
                .append("email", "ana@test.local")
                .append("password", "hash");

        User user = converter.read(User.class, document);

        assertEquals(id.toHexString(), user.getId());
        assertEquals("Ana", user.getName());
        assertEquals("ana@test.local", user.getEmail());
    }

    @Test
    @DisplayName("un Role con _class de un paquete que no existe se lee igual")
    void roleConClassViejo() {
        ObjectId id = new ObjectId();
        Document document = new Document("_id", id)
                .append("_class", OLD_PACKAGE + "Role")
                .append("name", "admin")
                .append("description", "Administrador");

        Role role = converter.read(Role.class, document);

        assertEquals(id.toHexString(), role.getId());
        assertEquals("admin", role.getName());
    }
}
