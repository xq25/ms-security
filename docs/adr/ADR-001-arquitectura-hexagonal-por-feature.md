# ADR-001: Arquitectura hexagonal organizada por feature

- **Estado:** Aceptado
- **Fecha:** 2026-12-08
- **Área:** Arquitectura
- **Equivale a:** ms-clasificator ADR-001 (y ADR-002, adaptado a Mongo)

## Contexto
El código está organizado por capa técnica (`Controllers/`, `Services/`, `Repositories/`, `Models/`, `configurations/`, `interceptors/`). Esto causa:

- `SecurityService` mezcla registro, login, OAuth, 2FA, reset de contraseña, validación de permisos y `authorize`.
- Los servicios usan directamente repositorios Spring Data, JJWT, Firebase, SMTP y `RestTemplate` hacia ms-clasificator.
- La API devuelve documentos de Mongo: por los `@DBRef`, el hash de la contraseña de `User` sale en `Profile`, `Session` y `UserRole` ([plan](../refactor/PLAN-REFACTOR.md), P-2).
- No hay frontera visible entre identidad, control de acceso e integración entre servicios.

## Decisión
1. **Organización por feature.** Cada feature agrupa todo lo suyo:
   ```
   <feature>/
   ├── api/                 Controllers REST
   │   ├── dto/             DTOs de entrada/salida
   │   └── mapper/          Conversión documento ↔ DTO
   ├── application/         Servicios (casos de uso)
   │   └── port/out/        Interfaces que la aplicación necesita (persistencia, servicios externos)
   ├── domain/              Documentos y enums del dominio
   └── infrastructure/      Adaptadores: persistence/ (Spring Data Mongo), jwt/, firebase/, mail/, http/...
   ```
2. **Features definidas:**

   | Feature | Contenido |
   |---------|-----------|
   | `user` | User, Profile, fotos |
   | `auth` | Session; registro, login manual y OAuth, 2FA, reset, logout; JWT, Firebase, captcha, correo |
   | `access` | Role, Permission, RolePermission, UserRole; decisión de acceso (`permissions-validation`, `authorize`) y pertenencia |
   | `integration` | Endpoints para otros microservicios (`getway/security/api/**`) y cliente hacia ms-clasificator |
   | `shared` | ApiResponse, excepciones de dominio, manejo global de errores, paginación |
   | `platform` | Configuración transversal (CORS, Web, Mongo, Firebase) y `SecurityInterceptor` |

3. **Regla de dependencia:** `api → application → domain`. `infrastructure` implementa los puertos de `application`. Ni `domain` ni `application` importan Spring Web, Spring Data, el driver de Mongo, JJWT ni Firebase. Entre features solo se permiten dependencias hacia `domain` o `application` de la otra feature, nunca hacia su `infrastructure` ni hacia sus repositorios.

4. **Documentos Mongo en `domain` (temporal).** Las clases `@Document` se mantienen como modelo de dominio. El aislamiento de la persistencia se logra con puertos de repositorio (ADR-006). La separación entre modelo de dominio y documento de persistencia se hará por agregado cuando las anotaciones impidan modelar una regla de negocio o cambie el motor de base de datos.

5. **Aplicación incremental** (fases del plan, sección 9):
   - Fase 2: reorganizar paquetes, DTOs y mappers. Mientras dure, los servicios siguen usando los repositorios Spring Data, que ya viven en `infrastructure/persistence`.
   - Fase 3: puertos de persistencia y de servicios externos; división de `SecurityService` por caso de uso.
   - Verificación automática de la regla: requiere una librería (por ejemplo ArchUnit) y queda pendiente de aprobación según ADR-003.

   Ejemplo del resultado en la fase 3:
   ```
   Hoy:    Services/ProfileService ──► Repositories/ProfileRepository (MongoRepository)
   Luego:  user/application/ProfileService ──► user/application/port/out/ProfileRepository (interfaz propia)
                                                    ▲
           user/infrastructure/persistence/ProfilePersistenceAdapter ──► ProfileMongoRepository
   ```

## Alternativas consideradas
- **Mantener la organización por capa con subcarpetas.** Se descarta porque dispersa cada feature y no deja ver la frontera entre dominio e infraestructura.
- **Módulos Maven separados por capa.** Hace cumplir la regla en compilación, pero es demasiado costoso para el tamaño del servicio.
- **Separar ya documento Mongo y modelo de dominio.** Es lo más limpio, pero duplica unas 8 clases y sus mappers sin un beneficio inmediato.

## Consecuencias
- Cambiar Mongo, la librería de JWT, Firebase o el proveedor de correo solo requiere un adaptador nuevo.
- `SecurityService` se divide por caso de uso y cada parte se puede probar sin levantar Spring.
- Entre la fase 2 y la 3 la regla de dependencia se incumple de forma conocida y temporal: `application` importa repositorios de `infrastructure`.
- **Contratos** ([plan](../refactor/PLAN-REFACTOR.md), sección 7.1): mover paquetes no cambia rutas ni respuestas. `getway/security/api/**` conserva su nombre y `authorize` su contrato.
- **Colecciones:** `@Document` sin nombre toma el nombre de la clase. Toda clase de dominio que se renombre fija su colección con `@Document(collection = ...)` (ADR-002).
- **Campo `_class`:** los documentos guardados tienen `_class` con el paquete actual (`backend.ms_security.Models.*`). Se debe confirmar en la fase 1, con una prueba, que se siguen leyendo después de mover las clases.
