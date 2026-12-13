# Bugs y hallazgos conocidos

Comportamiento actual que las pruebas de caracterización fijan con `BUG CONOCIDO` en el `@DisplayName` ([ADR-005](adr/ADR-005-estrategia-de-pruebas.md)). Los códigos P-n y S-n son los del [plan de refactorización](refactor/PLAN-REFACTOR.md); B-n son bugs funcionales encontrados en la fase 1.

Cuando un bug se corrige en su rama `fix/`, su prueba cambia en el mismo PR y la fila pasa a **Corregido**, con el PR.

Ejecutar las pruebas unitarias (sin `contextLoads`, que necesita Mongo y Firebase):

```
mvnw test -Dtest='!MsSecurityApplicationTests'
```

## Seguridad

| Código | Comportamiento actual | Prueba | Se corrige con | Estado |
|---|---|---|---|---|
| P-1 | `UserService` leía y modificaba cualquier id: el servicio no sabía quién pedía el cambio. Ahora solo el dueño o un administrador; un usuario ajeno responde 404 | `UserServiceTest`, `OwnershipPolicyTest` | [ADR-008](adr/ADR-008-pertenencia-de-usuarios-y-perfiles.md) | **Corregido** (`fix/fase-4-pertenencia`) |
| P-2 | El hash de la contraseña salía en `GET /api/users/{id}`, `/api/profiles/user/{id}`, `/api/user-role/user/{id}`, `/api/sessions` y en las sesiones de login. Ahora las respuestas usan DTOs sin contraseña, y `User.password` es `WRITE_ONLY` como red de seguridad | `ApiExposureTest` | [ADR-009](adr/ADR-009-la-contrasena-nunca-sale.md) | **Corregido** (`fix/fase-4-contrasena`) |
| P-3 | `ProfileService` leía, creaba (con el `user` del cuerpo) y borraba perfiles de cualquier usuario. Ahora solo el dueño o un administrador, y un no administrador crea solo su perfil (el usuario sale del token) | `ProfileServiceTest` | ADR-008 | **Corregido** (`fix/fase-4-pertenencia`) |
| P-4 | `PUT /api/users/{id}` volvía a hashear lo que recibía: reenviar el hash guardaba el hash del hash, y con `password: null` respondía 500. Ahora ignora la contraseña; se cambia con `PUT /api/users/{id}/password`. P-5 (el reset usa el `PUT` general) queda del lado del front: F-3 de [integración](refactor/INTEGRACION-PENDIENTE.md) | `UserServiceTest`, `UserControllerTest` | ADR-009 | **Corregido** (`fix/fase-4-contrasena`) |
| P-6 | `DELETE /api/photos/delete` borraba el archivo que nombrara la URL, fuera de quien fuera. Ahora solo la foto del perfil propio, o un administrador; otra responde 404. `LocalPhotoStorage` sigue sin comprobar dueño: la regla vive en `PhotoService` | `PhotoServiceTest`, `LocalPhotoStorageTest` | ADR-008 | **Corregido** (`fix/fase-4-pertenencia`) |
| P-7 | `PUT /api/profiles/{id}` acepta cualquier URL en `photo`: un usuario puede poner en su perfil la URL de la foto de otro y luego borrarla con la regla de P-6. Cerrarlo exige registrar quién subió cada foto. Hallado en la fase 4 | — | Fase 7 (endurecimiento) | Pendiente |
| S-1 | El registro asignaba el rol que envía el cliente, también `admin`. Ahora asigna siempre `default.role.patient`; `defaultRoleId` se ignora | `RegisterUserTest`, `AuthControllerTest` | [ADR-014](adr/ADR-014-autenticacion-y-sesiones.md) | **Corregido** (`fix/registro-rol-por-defecto`) |
| S-2 | La clave JWT era aleatoria por instancia: otro arranque no reconocía los tokens. Ahora sale de `jwt.secret` (mínimo 64 bytes); sin ella el servicio no arranca | `JjwtTokenAdapterTest` | ADR-014 | **Corregido** (`fix/s2-clave-jwt`) |
| S-3 | `getUser` aceptaba cualquier token vigente sin consultar la sesión, y el token no llevaba id de sesión. Ahora el token lleva `sid` y solo sirve si su sesión existe, está activa y guarda ese token: `logout` lo revoca y el token del login no sirve antes del 2FA. La sesión del registro sigue naciendo activa sin 2FA (riesgo aceptado, ADR-014) | `AuthorizationServiceTest`, `JjwtTokenAdapterTest`, `SessionStarterTest` | ADR-014 | **Corregido** (`fix/s3-token-con-sesion`) |
| S-4 | El código 2FA siempre empezaba por `00` (10 000 valores) y `validatecode2FA` no comprobaba vencimiento ni limitaba intentos. Ahora: 6 dígitos reales, vence a los 5 minutos, 5 intentos y un solo uso | `SecureRandomCodeGeneratorTest`, `VerifySecondFactorTest`, `SessionStarterTest`, `AuthControllerTest` | ADR-014 | **Corregido** (`fix/s4-segundo-factor`) |
| S-5 | `get-temporal-session` convertía el token del correo en una sesión activa y completa, y al quedar activa no contaba como "usada". Ahora el enlace es de un solo uso (`jti`) y abre una sesión `password-reset` que solo permite `PUT /api/users/{propio}/password` y se cierra al cambiarla | `ResetPasswordTest`, `SessionStarterTest`, `AuthorizationServiceTest`, `JjwtTokenAdapterTest`, `UserServiceTest` | ADR-014 | **Corregido** (`fix/s5-reset-limitado`) |
| S-6 | Contraseñas con SHA-256 sin sal. Ahora con PBKDF2-HMAC-SHA256 con sal y 600 000 iteraciones; los hashes viejos se migran en el login | `Pbkdf2PasswordHasherTest`, `LoginTest`, `UserServiceTest` | [ADR-012](adr/ADR-012-hash-de-contrasenas.md) | **Corregido** (`fix/s6-pbkdf2`) |
| S-7 | Un usuario OAuth entraba por login manual con la contraseña `"OAUTH_USER"` (si recibía el 2FA en su correo). Ahora los nuevos no tienen contraseña y `"OAUTH_USER"` se rechaza siempre | `LoginTest`, `LoginOAuthTest`, `UserServiceTest` | ADR-014 | **Corregido** (`fix/s7-oauth-sin-contrasena`) |
| S-8 | `ValidatorsService` imprimía la cabecera `Authorization` y el token, y `assign-role` de `getway` imprimía la respuesta con el hash de la contraseña. Ahora se usa SLF4J sin secretos y el correo va enmascarado | `AuthorizationServiceTest`, `InternalControllerContractTest`, `MsNotificationsSenderTest` | [ADR-015](adr/ADR-015-endurecimiento.md) | **Corregido** (`fix/logger-sin-secretos`): sin secretos en el registro. La auditoría queda como mejora futura |
| S-9 | `GET /api/sessions` devuelve token y código 2FA | `SessionServiceTest`, `ApiExposureTest` | ADR-015 | Pendiente |
| S-11 | La URL se normaliza con regex: `me` no se reemplaza, `CC10203040` queda `CC?`, `/api/v2` queda `/api/v?` | `AuthorizationServiceTest` | [ADR-013](adr/ADR-013-coincidencia-de-permisos-por-patron.md) | Pendiente |
| S-14 | `assign-role` de `getway` no valida `secretKey` y nginx lo publica: cualquiera se asigna `doctor` o `patient` | `InternalControllerContractTest` | ADR-015 (`secretKey`); ms-clasificator ya envía el header | **Corregido** (`fix/assign-role-secret-key`): responde `401` sin `secretKey` válida |
| S-10 | `secretKey` se comparaba con `equals`. Ahora en tiempo constante (`MessageDigest.isEqual`); sin `ms.secret.key` configurada, toda petición interna responde `401` | `InternalControllerContractTest` | ADR-015 | **Corregido** (`fix/assign-role-secret-key`); quitar el valor por defecto de la configuración queda para la fase 7 |
| S-15 | Los roles del sistema se pueden duplicar, renombrar (`admin` → `ADMIN`) y borrar con sus asignaciones | `RoleServiceTest` | [ADR-010](adr/ADR-010-roles-permisos-y-script-de-inicializacion.md) | Pendiente — **nuevo** |
| S-16 | `PUT /api/public/security/logout` recibe solo el id de la sesión, sin token: quien conozca el id de una sesión ajena puede cerrarla. Hallado al diseñar la fase 5 | — (sin prueba todavía) | ADR-015 | Pendiente (fase 7) |

Sin prueba unitaria (se verifican de otra forma): S-12 (límites en nginx), S-13 (rutas inexistentes en el front).

## Funcionales

| Código | Comportamiento actual | Prueba | Se corrige con | Estado |
|---|---|---|---|---|
| B-1 | Si ms-clasificator falla, `existRelation` devolvía `false` y el usuario se podía borrar aunque tuviera relación clínica. Ahora el borrado responde 503 y no borra nada | `MsClasificatorClientTest`, `UserServiceTest` | [ADR-007](adr/ADR-007-puertos-hacia-servicios-externos.md) | **Corregido** (`fix/servicios-externos-503`) |
| B-2 | El enlace del correo de reset apunta siempre a `http://localhost:4200` | `ResetPasswordTest` | Pendiente de decisión (URL del front por configuración) | Pendiente |
| B-3 | `addRolePermission` no impide asignar dos veces el mismo permiso a un rol | `RolePermissionServiceTest` | Pendiente de decisión | Pendiente |
| B-4 | `POST /api/user-role/user/{u}/role/{r}` con un rol que el usuario ya tiene responde `404` (debería ser `409`) | `UserRoleControllerTest` | Cambiar a `ConflictException` (cambia el código que ve el front) | Pendiente — **nuevo** |
| B-5 | `POST /api/photos/upload` con un archivo vacío o que no es imagen responde `500` con el cuerpo por defecto de Spring (debería ser `400` con `ApiResponse`) | `PhotoControllerTest`, `PhotoServiceTest` | 400 con `ApiResponse` ([ADR-021](adr/ADR-021-dueno-de-las-fotos.md)) | **Corregido** (`fix/b9-b10-fotos`) |
| B-6 | `POST /api/users` y `PUT /api/users/{id}` no comprueban si el correo ya existe: crean un segundo usuario con el mismo correo. **Cualquier paciente puede poner en su usuario el correo de otra persona y dejarla sin login** (comprobado en Z-3). Desde ahí el login y `reset-password` de ese correo responden `500` (`IncorrectResultSizeDataAccessException`, con el correo completo en la traza). El registro sí lo comprueba, pero distingue mayúsculas. Hallado en las pruebas manuales (E-1) | `UserServiceTest`, `UserPersistenceAdapterTest` | `409` en `create`/`update`, correo normalizado e índice único ([ADR-018](adr/ADR-018-correo-unico-y-normalizado.md)) | **Corregido** (`fix/b6-correo-unico`) |
| B-7 | `PUT /api/public/security/logout` sin `id` en el cuerpo respondía `500` con el cuerpo por defecto de Spring. Al corregirlo aparecieron más rutas sin revisar sus datos: `register` y `POST /api/users` sin correo creaban un usuario sin correo, sin contraseña respondían `500`, y `PUT /api/users/{id}` sin correo lo borraba. Hallado en las pruebas manuales (E-1) | `LogoutTest`, `RegisterUserTest`, `UserServiceTest`, `UserPersistenceAdapterTest`, `AuthControllerTest` | 400 con `ApiResponse` ([ADR-019](adr/ADR-019-validacion-de-datos-de-entrada.md)) | **Corregido** (`fix/b7-cuerpo-invalido`) |
| B-8 | `POST /api/profiles` crea un segundo perfil aunque el usuario ya tenga uno; desde ahí `GET /api/profiles/user/{id}` responde `500` (dos resultados). Hallado en las pruebas manuales (Z-4) | `ProfileServiceTest`, `UserServiceTest`, `ProfilePersistenceAdapterTest`, `ProfileControllerTest` | `409` si ya tiene perfil, usuario obligatorio para el administrador e índice único parcial ([ADR-020](adr/ADR-020-un-perfil-por-usuario.md)) | **Corregido** (`fix/b8-perfil-unico`) |
| B-9 | Borrar una foto (`DELETE /api/photos/delete`) no limpia el campo `photo` del perfil: queda apuntando a un archivo que ya no existe. Hallado en las pruebas manuales (Z-5) | `PhotoServiceTest` | Borrar la foto deja sin foto a los perfiles que la usan ([ADR-021](adr/ADR-021-dueno-de-las-fotos.md)) | **Corregido** (`fix/b9-b10-fotos`) |
| B-10 | Una foto subida que no se guarda en el perfil (por ejemplo, el usuario cancela) ya no la puede borrar su dueño: `DELETE /api/photos/delete` responde 404 por la regla de P-6 y el archivo queda en disco para siempre. Hallado en las pruebas manuales (F-1) | `PhotoServiceTest`, `LocalPhotoStorageTest` | El dueño va en el nombre del archivo ([ADR-021](adr/ADR-021-dueno-de-las-fotos.md)) | **Corregido** (`fix/b9-b10-fotos`) |
| B-11 | `DELETE /api/users/{id}` borra el usuario, su perfil y sus roles, pero no sus sesiones: quedan en `session` apuntando a un usuario que ya no existe (visto en C-2) | — | — | Pendiente de decisión (borrarlas o cerrarlas al borrar el usuario) |

## Rendimiento

| Código | Comportamiento actual | Medición | Se corrige con | Estado |
|---|---|---|---|---|
| R-1 | Cada `@DBRef` se carga con una consulta aparte. Una petición autorizada (también `authorize` de ms-clasificator) hace unas 15 consultas: 1,6 s desde local contra Atlas (~100 ms por consulta). `GET /api/role-permission/role/{id}` de `admin` tarda 33 s. Hallado en las pruebas manuales (P-1) | [pruebas/persistencia-errores.md](refactor/pruebas/persistencia-errores.md) | Pendiente de decisión; relacionado con la comparación de permisos de la fase 6 (ADR-013) | Pendiente — **nuevo** |
