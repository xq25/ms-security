# ADR-006: Puertos de persistencia sobre Spring Data Mongo

- **Estado:** Aceptado
- **Fecha:** 2026-12-08
- **Área:** Persistencia
- **Equivale a:** ms-clasificator ADR-007

## Contexto
Los servicios inyectan interfaces que extienden `MongoRepository` y a veces usan repositorios de otros features (por ejemplo, `ValidatorsService` usa los de usuarios, roles y permisos). Con eso, la lógica depende de Spring Data y los features quedan acoplados entre sí.

Los documentos se relacionan con `@DBRef` (`Profile.user`, `Session.user`, `UserRole.user/role`, `RolePermission.role/permission`), lo que arrastra el `User` completo, con su contraseña, a las respuestas.

## Decisión

### 1. Nombres
| Pieza | Ubicación | Nombre | Ejemplo |
|-------|-----------|--------|---------|
| Puerto (interfaz pura) | `<feature>/application/port/out/` | `XRepository` | `UserRepository` |
| Repositorio Spring Data | `<feature>/infrastructure/persistence/` | `XMongoRepository` | `UserMongoRepository` |
| Adaptador | `<feature>/infrastructure/persistence/` | `XPersistenceAdapter` (`@Component`, visibilidad de paquete) | `UserPersistenceAdapter` |

- Un puerto por agregado: `User`, `Profile`, `Session`, `Role`, `Permission`, `RolePermission` y `UserRole` (confirmado el 2026-12-09, fase 3).
- El puerto expone **solo** los métodos que la aplicación usa, con nombres de dominio.
- Una búsqueda de un solo elemento devuelve `Optional<T>`, nunca `null`.
- El repositorio Spring Data queda con visibilidad de paquete: solo su adaptador lo usa.
- El puerto nunca expone `Page`, `Pageable`, `Example` ni tipos de Mongo. Si se agrega paginación, se usan `PageQuery` / `PageResult<T>` propios en `shared`, como en ms-clasificator.

### 2. Dueño de cada puerto
- Cada puerto pertenece al feature dueño de los datos y solo ese feature lo implementa.
- Otro feature puede depender del puerto o de un servicio de aplicación del dueño, nunca de su `infrastructure`.

### 3. `@DBRef`
- Se mantienen en esta fase: cambiarlos es una migración de datos.
- Ninguna entidad con `@DBRef` sale por la API: se responde con DTOs ([ADR-009](ADR-009-la-contrasena-nunca-sale.md)).
- Reemplazar `@DBRef` por ids se decide con su propio ADR si aparece una razón (rendimiento, consultas o separación de agregados).

### 4. Transacciones
Hoy no se usan transacciones de Mongo. El refactor no las agrega; si una operación necesita atomicidad entre colecciones, se decide con su ADR.

## Alternativas consideradas
- **Un puerto por caso de uso** (`FindUserByEmail`, `SaveUser`…). Se descarta: multiplica las clases sin aislar más.
- **Puertos genéricos (`CrudPort<T, ID>`).** Se descarta: expone operaciones que la aplicación no usa y ata los puertos a la forma de Spring Data.

## Consecuencias
- Cambiar el motor de persistencia de un feature solo requiere un adaptador nuevo.
- Los servicios se prueban simulando el puerto.
- Hay una clase adaptador más por agregado, con delegación repetitiva.
