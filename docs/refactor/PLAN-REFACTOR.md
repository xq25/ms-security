# Plan de refactorización de ms-security

- **Estado:** Propuesto (pendiente de aprobación del equipo)
- **Fecha:** 2026-12-08
- **Base revisada:** `main` en `983d663` (incluye `authorize`, ADR-014 fase 1 de ms-clasificator)
- **Repositorios relacionados:** ms-clasificator (`xq25/ms-clasificator`), front (`xq25/Image_Clasificator`, carpeta `demo-angular-nuevo`)

Este documento reúne el contexto, los requisitos y las decisiones pendientes para refactorizar ms-security. Es la entrada de las actividades del refactor: cada decisión que aquí aparece como **D-n** se cierra con un ADR (sección 2) antes de implementarse.

Nada de lo descrito como hallazgo se comprobó con una llamada real: sale de leer el código. La primera actividad del refactor (pruebas de caracterización) debe confirmarlo.

---

## 0. Hallazgos graves pendientes

Resumen de los hallazgos que más riesgo tienen hoy, ordenados por gravedad. El detalle está en la sección 4; aquí quedan para tratarlos y seguir su estado. Cada uno se cierra con su ADR y su PR, y se actualiza esta tabla.

| Prioridad | Hallazgo | Riesgo | Detalle | Fase | Estado |
|---|---|---|---|---|---|
| 1 | El registro público asigna el `defaultRoleId` que envía el cliente: cualquiera que conozca el id del rol `admin` puede registrarse como administrador | Escalada de privilegios | S-1 | Adelantada | Corregido (`fix/registro-rol-por-defecto`) |
| 2 | `POST getway/security/api/{userId}/assign-role/{doctor\|patient}` no valida `secretKey`, y nginx lo publica bajo `/api/security/`: cualquiera se asigna `doctor` o `patient` | Escalada a `doctor` | S-14 | Adelantada | Corregido (`fix/assign-role-secret-key`) |
| 3 | ms-clasificator: `POST /api/public/internal/register/doctor` y `/register/patient` son públicos y sin `secretKey`; cualquiera liga cualquier `userId` a un doctor o paciente y ms-security le asigna el rol | Escalada de privilegios entre servicios | 4.3, D-9 | Coordinada con ms-clasificator | Pendiente |
| 4 | `GET/PUT /api/users/{id}` y `/api/profiles/**` no comprueban el dueño; el hash de la contraseña sale en las respuestas; guardar el perfil cambia la contraseña | Acceso y modificación de datos ajenos; fuga de hashes | P-1…P-6 | 4 | Corregido en ms-security: pertenencia (P-1, P-3, P-6, `fix/fase-4-pertenencia`) y contraseña (P-2, P-4, `fix/fase-4-contrasena`). Falta el front (F-3 de integración del refactor, P-5) y P-7 (fase 7) |
| 5 | Tokens, cabecera `Authorization` y hash de la contraseña impresos en los logs | Fuga de credenciales | S-8 | 2 | Corregido (`fix/logger-sin-secretos`); la auditoría queda como mejora futura (sección 10) |
| 6 | Código 2FA con solo 10 000 valores, endpoint público sin límite de intentos | Fuerza bruta del segundo factor | S-4, S-12 | 5 y 7 | S-4 corregido (`fix/s4-segundo-factor`); el límite por IP (S-12) está listo para nginx (integración del refactor, I-12, `fix/f7-secreto-y-limites`) |
| 7 | `logout` no invalida el JWT; el token no se contrasta con la sesión | Sesiones robadas siguen vivas | S-3 | 5 | Corregido (`fix/s3-token-con-sesion`) |
| 8 | Clave JWT aleatoria en cada arranque | Todas las sesiones caen al reiniciar; no escala a varias instancias | S-2 | 5 | Corregido (`fix/s2-clave-jwt`) |
| 9 | Contraseñas con SHA-256 sin sal | Hashes reversibles por diccionario si se filtran | S-6, D-4 | 5 | Corregido (`fix/s6-pbkdf2`) |
| 10 | Usuarios OAuth con contraseña fija `"OAUTH_USER"` | Suplantación vía login manual (requiere acceso al correo por el 2FA) | S-7 | 5 | Corregido (`fix/s7-oauth-sin-contrasena`) |
| 11 | El token de reset se convierte en una sesión completa con todos los roles | Alcance excesivo de un enlace enviado por correo | S-5 | 5 | Corregido (`fix/s5-reset-limitado`) |
| 12 | `GET /api/sessions` devuelve tokens y códigos 2FA | Fuga de credenciales para quien tenga la ruta | S-9 | 7 | Corregido (`fix/f7-sesiones`) |
| 13 | Los roles del sistema se pueden renombrar, duplicar o borrar desde la API (ms-clasificator decide quién es admin por el nombre) | Escalada para quien tenga las rutas de roles | S-15 | 6 | Corregido (`feat/f6-roles-del-sistema`) |

Mientras no se corrijan las prioridades 1 a 4, **no asignar a `Patient` las rutas `GET/PUT /api/users/?`** y revisar que el id del rol `admin` no se exponga en el front ni en respuestas públicas.

---

## 1. Propósito y principios

ms-security es el servicio de identidad del sistema: usuarios, perfiles, sesiones, login (manual con captcha + 2FA, y OAuth con Firebase), roles, permisos por ruta y la decisión `authorize` que usa ms-clasificator.

El refactor persigue, en este orden:

1. **Seguridad — Defense in Depth.** Ninguna capa confía en que otra ya validó. Cada control (borde, autenticación, autorización por ruta, pertenencia del dato, datos en reposo, registro) debe sostenerse solo. Ver sección 6.
2. **Diseño — DIP, SRP y bajo acoplamiento.**
   - **DIP:** la capa `application` depende de puertos (interfaces) propios; Mongo, JWT, Firebase, SMTP, captcha, almacenamiento de fotos y ms-clasificator son adaptadores en `infrastructure`.
   - **SRP:** un servicio por caso de uso o por agregado. `SecurityService` hoy mezcla registro, login, OAuth, 2FA, reset de contraseña, validación de permisos y `authorize`; se divide.
   - **Bajo acoplamiento:** la API expone DTOs, nunca entidades de Mongo (hoy un `@DBRef` a `User` arrastra el hash de la contraseña a `Profile`, `Session` y `UserRole`). Los features se hablan por puertos o servicios de aplicación, no por repositorios ajenos.
3. **Mínimo privilegio** en roles y permisos, con un script de inicialización versionado (sección 5).
4. **Sin romper contratos** que usan el front y ms-clasificator (sección 7), salvo cambios decididos por ADR.
5. **Afectar lo menos posible la interacción con ms-clasificator.** El refactor es interno a ms-security: ms-clasificator no debería necesitar cambios de código para seguir funcionando. La sección 7.1 analiza qué tan posible es y qué excepciones hay.

---

## 2. Manejo de decisiones (ADR)

ms-security adopta el mismo esquema de ADR que ms-clasificator (`ms-clasificator/docs/adr/README.md`):

- **Ubicación:** `ms-security/docs/adr/`, con índice en `docs/adr/README.md`.
- **Numeración propia:** empieza en `ADR-001`. Cuando una decisión de ms-security dependa de una de ms-clasificator, se cita así: `ms-clasificator ADR-014`.
- **Un archivo por decisión:** `ADR-NNN-titulo-en-kebab-case.md`.
- **Inmutable después de aceptado:** si la decisión cambia, se crea un ADR nuevo y el viejo pasa a `Reemplazado por ADR-NNN` (o `Modificado por`).
- **Cuándo se escribe:** toda decisión de arquitectura, seguridad, persistencia, contrato de API, dependencias o proceso. Se escribe **antes** de implementar, en estado `Propuesto`, y pasa a `Aceptado` con la aprobación del equipo.
- **Proceso por decisión:** explicar y dar un ejemplo → el equipo aprueba → ADR `Aceptado` → implementación en su rama → PR.

Plantilla (igual a la de ms-clasificator):

```markdown
# ADR-XXX: Título

- **Estado:** Propuesto | Aceptado | Reemplazado por ADR-YYY
- **Fecha:** AAAA-MM-DD
- **Área:** Arquitectura | Seguridad | Persistencia | Código | Gobierno | Infraestructura

## Contexto
Qué problema o fuerza motiva la decisión.

## Decisión
Qué se decidió, en concreto.

## Alternativas consideradas
Opciones descartadas y por qué.

## Consecuencias
Qué se gana, qué se pierde, qué queda pendiente.
```

### ADR iniciales propuestos

Los primeros ADR replican lo que ya funcionó en ms-clasificator, adaptado a Mongo:

| # | Título | Equivale en ms-clasificator |
|---|---|---|
| 001 | Arquitectura hexagonal organizada por feature | ADR-001 |
| 002 | Convención de nombres y paquetes; preservar contrato al renombrar | ADR-003 |
| 003 | Política de dependencias (ninguna librería sin aprobación) | ADR-004 |
| 004 | Estrategia de ramas e integración vía PR | ADR-005, ADR-006 |
| 005 | Estrategia de pruebas (caracterización primero) | ADR-008 |
| 006 | Puertos de persistencia sobre Spring Data Mongo | ADR-007 |
| 007 | Puertos hacia servicios externos (JWT, Firebase, SMTP, captcha, fotos, ms-clasificator) y manejo de sus errores | ADR-009, ADR-012 |
| 008 | Pertenencia de usuarios y perfiles (dueño o administrador) | ADR-014 |
| 009 | La contraseña nunca sale en una respuesta; cambio de contraseña como acción aparte | — |
| 010 | Roles, permisos mínimos y script de inicialización | — |
| 011 | Defense in Depth: controles por capa | — |

El resto de decisiones abiertas (sección 8) generan sus propios ADR.

---

## 3. Arquitectura objetivo: features hexagonales

Misma regla que ms-clasificator: `api → application → domain`; `infrastructure` implementa los puertos de `application`. Ninguna clase de `application` importa Spring Web, Spring Data, Mongo, JJWT ni Firebase.

```
src/main/java/backend/ms_security/
├── user/            Usuarios, perfiles y fotos
│   ├── api/             UserController, ProfileController, PhotoController (+ dto/, mapper/)
│   ├── application/     UserService, ProfileService, PasswordService, port/out/
│   ├── domain/          User, Profile
│   └── infrastructure/  persistence/ (Mongo), storage/ (fotos locales)
├── auth/            Autenticación y sesiones
│   ├── api/             AuthController (rutas /api/public/security/login..., register, 2FA, reset)
│   ├── application/     RegisterUser, Login, LoginOAuth, VerifySecondFactor, ResetPassword, Logout
│   ├── domain/          Session
│   └── infrastructure/  jwt/, firebase/, captcha/, mail/, persistence/
├── access/          Roles, permisos y decisión de acceso
│   ├── api/             RoleController, PermissionController, RolePermissionController, UserRoleController,
│   │                    AuthorizeController (permissions-validation, authorize)
│   ├── application/     AuthorizationService (regla de ruta), OwnershipPolicy (dueño o admin), port/out/
│   ├── domain/          Role, Permission, RolePermission, UserRole, Actor
│   └── infrastructure/  persistence/
├── integration/     Endpoints para otros microservicios (hoy getway/security/api/**)
│   ├── api/             InternalController (header secretKey)
│   ├── application/
│   └── infrastructure/  http/ (cliente hacia ms-clasificator)
├── shared/          ApiResponse, excepciones de dominio, GlobalExceptionHandler, paginación
└── platform/        config/ (CORS, Web, Mongo) y security/ (SecurityInterceptor, Actor de la petición)
```

### Puertos previstos (DIP)

| Puerto (`application/port/out`) | Adaptador | Reemplaza a |
|---|---|---|
| `UserRepository`, `ProfileRepository`, `SessionRepository`, `RoleRepository`, `PermissionRepository`, `RolePermissionRepository`, `UserRoleRepository` | `XPersistenceAdapter` + `XMongoRepository` | Repositorios Spring Data usados directo desde servicios |
| `TokenIssuer` / `TokenVerifier` | `JjwtTokenAdapter` | `JwtService` |
| `PasswordHasher` | Adaptador de hash (ver D-4) | `EncryptionService` (SHA-256 sin sal) |
| `ExternalIdentityVerifier` | `FirebaseIdentityVerifier` | `FirebaseAuthService` |
| `NotificationSender` | `SmtpNotificationSender` | `NotificationService` |
| `CaptchaVerifier` | `RecaptchaVerifier` | `CaptchaService` |
| `PhotoStorage` | `LocalPhotoStorage` | `PhotoStorageService` (ya es interfaz) |
| `ClinicalRelationChecker` | `MsClasificatorClient` | `ClasificatorService` |
| `CurrentActor` | `RequestCurrentActor` (atributo que deja el interceptor) | `ValidatorsService.getUser(request)` repartido |

### Reglas de código

- **DTOs en la API.** `UserResponseDTO` no tiene campo `password`. `ProfileResponseDTO` lleva `userId` (y como mucho `name`/`email`), no el `User` completo. Mappers manuales, uno por entidad.
- **Errores por excepción, no por `ApiResponse.error` + `contains(...)` en el controlador.** Excepciones de dominio (`NotFoundException`, `ForbiddenActionException`, `ConflictException`, `InvalidRequestException` → 400, `ExternalServiceException`) traducidas por un `GlobalExceptionHandler`, con `ApiResponse` también en los errores y en el `SecurityInterceptor`.
- **Inyección por constructor**, sin `@Autowired` en campos (facilita pruebas sin Spring).
- **Sin `System.out`.** Logger con niveles; nunca registrar tokens, códigos 2FA, contraseñas ni la cabecera `Authorization` (hoy `ValidatorsService` imprime el header y el token completos).

---

## 4. Hallazgos que el refactor debe resolver

### 4.1 Pertenencia de usuarios y perfiles (revisión del commit `983d663`)

| # | Hallazgo | Dónde |
|---|---|---|
| P-1 | `GET/PUT /api/users/{id}` usan el id de la ruta sin compararlo con el usuario del token. El interceptor solo valida ruta + método. El PUT cambia `name`, `email` y `password`. | `UserController`, `UserService.findById/update` |
| P-2 | `User.password` se serializa: el hash sale en `GET /api/users/{id}` y en todo lo que incluye `User` por `@DBRef`: `Profile`, `Session` (respuesta de `get-temporal-session` y de `validateCode2FA`) y `UserRole`. | `Models/User.java` |
| P-3 | `ProfileService` no comprueba pertenencia: con los permisos actuales de `Patient` un paciente puede leer, editar o borrar el perfil de otro usuario. `POST /api/profiles` acepta un `user` arbitrario en el cuerpo. | `ProfileService` |
| P-4 | El PUT de usuario vuelve a cifrar lo que recibe. La pantalla de perfil del front reenvía el hash en cada guardado (`profile.component.ts:95`, y también dentro del `user` del perfil, línea 165), así que guardar el perfil cambia la contraseña de inicio de sesión. Si llega `password: null` (edición de usuario del admin, `users/list.component.ts` modo 2) `convertSHA256(null)` probablemente falla. | `UserService.update` |
| P-5 | El flujo "olvidé mi contraseña" guarda la contraseña nueva con el mismo `PUT /api/users/{id}` (`forgot-password.component.ts:191`). Al separar el cambio de contraseña, este flujo necesita la ruta nueva. | front |
| P-6 | `DELETE /api/photos/delete?url=...` borra cualquier foto por URL, sin comprobar de quién es. | `PhotoController` |
| P-7 | `PUT /api/profiles/{id}` acepta cualquier URL en `photo`; con la regla de P-6, un usuario podría apuntar su perfil a la foto de otro y borrarla. Cerrarlo exige registrar quién subió cada foto (fase 7). Hallado en la fase 4. **Corregido** con el dueño en el nombre del archivo ([ADR-021](../adr/ADR-021-dueno-de-las-fotos.md), `fix/b9-b10-fotos`). | `ProfileService.update` |

**Solución acordada (2026-12-08, plan aprobado por el equipo para ejecutarse dentro de este refactor):**

1. `OwnershipPolicy` en `access/application`: deja pasar al **dueño** (usuario del token) y a los roles **`admin`** y **`Security Admin`** (comparación sin distinguir mayúsculas). Se aplica en los servicios, no en los controladores:
   - `GET` y `PUT /api/users/{id}`, `PUT /api/users/{id}/password`;
   - `GET`, `PUT`, `DELETE /api/profiles/{id}` y `GET /api/profiles/user/{userId}`;
   - `POST /api/profiles`: un usuario no administrador solo crea su propio perfil (el `userId` sale del token, no del cuerpo);
   - `GET /api/profiles` y `GET /api/users`: solo administradores;
   - `DELETE /api/photos/delete`: solo la foto del perfil propio (o administrador).
   - Un recurso ajeno responde **igual que si no existiera** (`404 "Usuario no encontrado"` / `"Perfil no encontrado"`), como ms-clasificator ADR-014. Ver D-6.
2. **La contraseña nunca sale en una respuesta:** DTOs de respuesta sin contraseña. Mientras existan entidades en la API, `@JsonProperty(access = WRITE_ONLY)` en `User.password` como red de seguridad (viene con Jackson, sin dependencias nuevas).
3. **`PUT /api/users/{id}`** solo actualiza `name` y `email`; ignora `password`.
4. **`PUT /api/users/{id}/password`** con `{"password": "..."}`: dueño o administrador; hashea una sola vez. Lo usan el perfil (si se ofrece cambiar contraseña) y el reset de contraseña. Debe darse de alta como permiso (sección 5).
5. **Front:** el perfil deja de enviar `password`; el reset usa la ruta nueva.
6. **Pruebas:** un usuario no puede leer ni modificar el usuario o el perfil de otro; un administrador sí; ninguna respuesta contiene `password`; el PUT no altera la contraseña.

### 4.2 Otros hallazgos de seguridad (revisión de este documento)

| # | Hallazgo | Riesgo | Dónde |
|---|---|---|---|
| S-1 | **El registro público acepta el rol del cliente.** `POST /api/public/security/register` recibe `defaultRoleId` en el cuerpo y lo asigna sin restricción: cualquiera que conozca el id del rol `admin` puede registrarse como administrador. | Escalada de privilegios | `SecurityService.register` |
| S-2 | **Clave JWT aleatoria por arranque** (`Keys.secretKeyFor(HS512)`): cada reinicio invalida todas las sesiones y no permite varias instancias. `jwt.secret` existe en la configuración pero no se usa. | Disponibilidad / escalado | `JwtService` |
| S-3 | **El token no se revoca:** `getUser` solo valida firma y vencimiento; no consulta la `Session`. `logout` marca la sesión pero el JWT sigue sirviendo hasta que vence. Además el token del login no exige que la sesión haya pasado el 2FA (`active`). *Confirmado con prueba (fase 1).* | Sesiones robadas siguen vivas | `ValidatorsService.getUser` |
| S-4 | **Código 2FA débil:** `nextInt(10000)` formateado a 6 dígitos → solo 10 000 valores (`00xxxx`). `validateCode2FA` es público y sin límite de intentos ni de vencimiento comprobado en servidor. | Fuerza bruta del 2FA | `JwtService.generateCode2FA`, `SecurityService.validatecode2FA` |
| S-5 | **El token de reset es una sesión completa:** `get-temporal-session` convierte el token del correo en una sesión con todos los roles del usuario, no en un permiso limitado a cambiar la contraseña. | Alcance excesivo | `SecurityService.getTemporalSession` |
| S-6 | **Contraseñas con SHA-256 sin sal** y comparación con `equals`. | Hashes reversibles por diccionario si se filtran | `EncryptionService` |
| S-7 | **Usuarios OAuth con contraseña `"OAUTH_USER"`** hasheada: cualquiera que conozca el correo de un usuario OAuth podría entrar con login manual usando esa cadena (si pasa captcha y 2FA al correo). *Confirmado con prueba (fase 1).* | Suplantación | `SecurityService.loginOAuth` |
| S-8 | **Tokens y headers en los logs** (`System.out` de `Authorization` y del Bearer). | Fuga de credenciales | `ValidatorsService` |
| S-9 | **`GET /api/sessions` y `GET /api/sessions/{id}`** devuelven token y código 2FA de las sesiones. | Fuga de credenciales (si el rol tiene la ruta) | `SessionController` |
| S-10 | **`secretKey` entre servicios** comparado con `equals` (no en tiempo constante) y con valor por defecto en la configuración. | Débil ante filtración | `SecurityGetwayController` |
| S-11 | **Coincidencia de permisos por regex** (`[0-9a-fA-F]{24}|\d+` → `?`): `me` no coincide con `?`, un documento `CC10203040` queda `CC?` (un permiso por tipo de documento), y cualquier segmento numérico de cualquier ruta se vuelve comodín. | Permisos frágiles y difíciles de razonar | `ValidatorsService.evaluateRolePermission` |
| S-12 | **Sin límite de intentos** en login, 2FA, reset ni registro. | Fuerza bruta / abuso | todo `/api/public/security/**` |
| S-13 | El front llama a `/api/public/security/user-exist/email/{email}` y `/user/email/{email}`, que **no existen** en ms-security (existen bajo `getway/security/api`, con `secretKey`). Código muerto o roto. | Contrato inconsistente | `security.ts:151,159` del front |
| S-14 | **`assign-role` sin `secretKey`:** las otras rutas de `getway` la validan, esta no. nginx reenvía `/api/security/**` sin filtrar, así que la ruta es accesible desde fuera y permite asignarse `doctor` o `patient`. Hallado en la fase 1. | Escalada de privilegios | `SecurityGetwayController.assingDefaultRole` |
| S-15 | **Roles del sistema sin protección:** `Role.name` no es único y la API permite renombrar, duplicar o borrar `admin`, `doctor` o `patient`. Hallado en la fase 1; se corrige con ADR-010. | Escalada / pérdida de asignaciones | `RoleService` |
| S-16 | **`logout` sin token:** `PUT /api/public/security/logout` recibe solo `{ id }` y cierra esa sesión. Quien conozca el id de una sesión ajena (por ejemplo, de una respuesta de `GET /api/sessions`, S-9) puede cerrarla. Debe exigir el token de la propia sesión. Hallado al diseñar la fase 5; se corrige en la fase 7. | Cierre de sesiones ajenas | `AuthController.logout`, `Logout` |

### 4.3 Hallazgos fuera de ms-security (para el equipo de ms-clasificator)

No se tocan en este refactor; se registran para que ms-clasificator los decida:

- **`POST /api/public/internal/register/doctor` y `/register/patient` son públicos y sin `secretKey`.** Cualquiera puede ligar cualquier `userId` a un doctor o paciente nuevo, y el alta pide a ms-security asignar el rol `Doctor`/`Patient` a ese usuario. Combinado con S-1, es otra vía de escalada. Lo llama el front en el registro, así que la corrección necesita un flujo coordinado (por ejemplo, que el registro lo orqueste ms-security o que ms-clasificator exija el token del usuario y solo cree el vínculo para él mismo).
- `exist-relation*` y `exists-doctor-in-area` son públicos: permiten saber si un `userId` es doctor o paciente. Fuga menor.

---

## 5. Roles y permisos (mínimo privilegio) y script de inicialización

### 5.1 Modelo

- **ms-security decide la acción** (rol + método + ruta). **El servicio dueño del dato decide sobre qué datos** (ms-clasificator `AccessPolicy`, ms-security `OwnershipPolicy`). Las dos capas se aplican siempre (Defense in Depth): un permiso de ruta mal asignado no basta para tocar datos ajenos, y una regla de pertenencia con un bug no abre rutas que el rol no tiene.
- Un permiso es `{url, method, model}` con los ids de la URL escritos como `?` (mientras se mantenga la regla actual; ver D-5).
- Las rutas `/api/public/**` (ambos servicios) y `getway/security/api/**` no pasan por permisos.

### 5.2 Roles

| Rol | Para qué | No puede |
|---|---|---|
| `Patient` | Ver sus visitas, diagnósticos e imágenes; gestionar su perfil y su foto | Escribir datos clínicos (ms-clasificator `requireClinicalWrite()` lo rechaza aunque tuviera la ruta); ver clasificaciones; ver otros usuarios |
| `Doctor` | Atender: pacientes, historias, datos clínicos, diagnósticos, subir imágenes; clasificar su cola; leer los catálogos que usa | Administrar catálogos (CIE-10, tipos de imagen, datos primitivos, áreas, datasets), doctores ni seguridad |
| `admin` | Administración funcional de ms-clasificator: catálogos, datasets, doctores, áreas, y todo lo clínico | Ver D-1: si administra también ms-security |
| `Security Admin` | Administración de ms-security: usuarios, roles, permisos, asignaciones, sesiones | Datos clínicos (no tiene rutas de ms-clasificator) |

Un usuario puede tener varios roles (hoy 9 de los 11 usuarios con `Patient` también son `Doctor`). Para probar un rol hay que usar un usuario que solo tenga ese rol.

### 5.3 Matriz de permisos

> Desde `feat/f6-script-inicializacion` la fuente única es [`docker/init/permisos.json`](../../docker/init/permisos.json), con las decisiones de [ADR-010](../adr/ADR-010-roles-permisos-y-script-de-inicializacion.md) §6. Esta tabla queda como la propuesta original.

Leyenda: **P** = Patient, **D** = Doctor, **A** = admin, **S** = Security Admin. Derivada de los controladores de ambos servicios, de las llamadas del front (`src/app/services/**`, `side-bar.service.ts`) y de ms-clasificator ADR-014. Las filas marcadas *(confirmar)* dependen de una pantalla cuyo uso exacto por rol hay que verificar en el refactor.

#### ms-security — rutas propias

| Permiso | Modelo | P | D | A | S | Nota |
|---|---|:-:|:-:|:-:|:-:|---|
| `GET /api/users` | User | | | ✓¹ | ✓ | Listado: solo administradores |
| `GET /api/users/?` | User | ✓ | ✓ | ✓ | ✓ | Pertenencia: dueño o admin |
| `GET /api/users/email/?` | User | | | | ✓ | *(confirmar uso)*; el correo no se normaliza con `?` (ver D-5) |
| `POST /api/users` | User | | | | ✓ | |
| `PUT /api/users/?` | User | ✓ | ✓ | ✓¹ | ✓ | Solo `name`/`email`; pertenencia |
| `PUT /api/users/?/password` | User | ✓ | ✓ | ✓¹ | ✓ | **Nuevo**; pertenencia; lo usa el reset |
| `DELETE /api/users/?` | User | | | | ✓ | |
| `POST/DELETE /api/users/?/profile/?` | User | | | | ✓ | Uso interno; *(confirmar si se elimina)* |
| `POST/DELETE /api/users/?/session/?` | User | | | | | Solo uso interno (login); **ningún rol** |
| `GET /api/profiles` | Profile | | | | ✓ | |
| `GET /api/profiles/?` | Profile | | | | ✓ | El front usa `user/?`; *(confirmar)* |
| `GET /api/profiles/user/?` | Profile | ✓ | ✓ | ✓ | ✓ | Pertenencia |
| `POST /api/profiles` | Profile | ✓ | ✓ | ✓ | ✓ | Solo el propio (userId del token) |
| `PUT /api/profiles/?` | Profile | ✓ | ✓ | ✓ | ✓ | Pertenencia |
| `DELETE /api/profiles/?` | Profile | | | | ✓ | El front no lo usa; se quita a `Patient` |
| `POST /api/photos/upload` | Photo | ✓ | ✓ | ✓ | ✓ | |
| `DELETE /api/photos/delete` | Photo | ✓ | ✓ | ✓ | ✓ | Solo la foto propia (P-6) |
| `GET/POST/PUT/DELETE /api/roles[/?]` | Role | | | | ✓ | |
| `GET/POST/PUT/DELETE /api/permissions[/?]` | Permission | | | | ✓ | |
| `GET /api/role-permission/role/?`, `.../permission/?`, `POST .../role/?/permission/?`, `DELETE /api/role-permission/?` | RolePermission | | | | ✓ | |
| `GET /api/user-role/user/?`, `.../role/?`, `POST .../user/?/role/?`, `DELETE /api/user-role/?` | UserRole | | | | ✓ | Asignar roles es la acción más sensible: solo `S` |
| `GET/PUT/DELETE /api/sessions[/?]`, `POST /api/sessions` | Session | | | | ✓² | ² Ver S-9: no devolver token ni código |

¹ Si D-1 decide que `admin` también administra ms-security, `admin` recibe todas las filas de `S`.

#### ms-clasificator

Rutas con `{id}` escritas como `?`. `count` alimenta los contadores del Panel (`stats.service.ts`).

| Recurso / permisos | P | D | A | Nota |
|---|:-:|:-:|:-:|---|
| **Pacientes** `GET /api/patients/user-id/?`, `GET /api/patients/document/CC?`, `GET /api/patients/document/TI?`, `GET /api/patients/?` | ✓ | ✓ | ✓ | Recorrido "Mis visitas médicas" (ADR-014) |
| `GET /api/patients`, `GET /api/patients/search/by-document`, `GET /api/patients/count` | | ✓ | ✓ | |
| `POST /api/patients`, `PUT /api/patients/?` | | ✓ | ✓ | |
| `DELETE /api/patients/?` | | | ✓ | Ver D-2 |
| **Historias** `GET /api/clinical-records/patient/?`, `GET /api/clinical-records/?` | ✓ | ✓ | ✓ | |
| `GET /api/clinical-records`, `.../count` | | ✓ | ✓ | |
| `POST /api/clinical-records`, `PUT /api/clinical-records/?`, `PUT /api/clinical-records/?/patient/?` | | ✓ | ✓ | |
| `DELETE /api/clinical-records/?` | | | ✓ | Ver D-2 |
| **Datos clínicos** `GET /api/patient-datums/clinical-record/?` | ✓ | ✓ | ✓ | |
| `GET /api/patient-datums[/?]`, `.../count`, `.../primitive-datum/?` | | ✓ | ✓ | |
| `POST /api/patient-datums`, `PUT/DELETE /api/patient-datums/?` | | ✓ | ✓ | |
| **Diagnósticos de la visita** `GET /api/diagnosis/clinical-record/?` | ✓ | ✓ | ✓ | |
| `GET /api/diagnosis[/?]`, `.../count`, `POST /api/diagnosis`, `DELETE /api/diagnosis/?` | | ✓ | ✓ | |
| **Imágenes** `GET /api/medical-images/clinical-record/?`, `GET /api/medical-images/?/content` | ✓ | ✓ | ✓ | |
| `GET /api/medical-images[/?]`, `.../count`, `.../image-type/?` | | ✓ | ✓ | |
| `POST /api/medical-images/upload`, `DELETE /api/medical-images/?` | | ✓ | ✓ | |
| `GET /api/medical-images/?/url` | | ✓ | ✓ | URL firmada de 60 s; *(confirmar si alguien la usa)* |
| `GET /api/medical-images/undianosed/doctor/me/image-type/?` y `/count` | | ✓ | ✓ | Cola propia |
| `GET /api/medical-images/undianosed/doctor/?/image-type/?` y `/count` | | | ✓ | Cola de otro doctor: solo admin |
| **Clasificación** `POST /api/image-diagnostics`, `DELETE /api/image-diagnostics/?`, `GET /api/image-diagnostics/?`, `.../doctor/?`, `.../image/?` | | ✓ | ✓ | `AccessPolicy`: crear/borrar solo las propias |
| `GET /api/image-diagnostics`, `.../count` | | ✓ | ✓ | *(confirmar si el doctor necesita el listado global)* |
| `POST /api/image-doctor-diagnostics`, `DELETE .../?`, `GET .../?`, `.../image-diagnostic/?` | | ✓ | ✓ | |
| `GET /api/image-doctor-diagnostics`, `.../count` | | ✓ | ✓ | *(confirmar)* |
| **Doctor propio** `GET /api/doctors/user-id/?`, `GET /api/doctor-areas/doctor/?` | | ✓ | ✓ | Menú de clasificación |
| `GET /api/doctors[/?]`, `.../count`, `.../code/?`, `.../search/by-code`; `POST/PUT/DELETE /api/doctors[/?]` | | | ✓ | |
| `GET /api/doctor-areas[/?]`, `.../count`, `.../area/?`; `POST /api/doctor-areas`; `DELETE /api/doctor-areas/?`, `.../doctor/?/area/?` | | | ✓ | |
| **Catálogos (lectura)** `GET /api/medical-diagnostics[/?]`, `.../search/by-name`, `.../search/by-code`, `.../parentId/?`, `.../count` | | ✓ | ✓ | Para diagnosticar y clasificar |
| `GET /api/primitive-datums[/?]`, `.../count` | | ✓ | ✓ | Para registrar datos clínicos |
| `GET /api/medical-image-types[/?]`, `.../search/by-name`, `.../area/?`, `.../count` | | ✓ | ✓ | Subir imágenes y menú de clasificación |
| `GET /api/evaluation-areas/?` | | ✓ | ✓ | Nombre del área en el menú *(confirmar)* |
| `GET /api/datasets/image-type/?`, `GET /api/dataset-categories/dataset/?`, `GET /api/diagnostic-category-datasets/dataset-category/?` | | ✓ | ✓ | Categorías a las que se desliza |
| **Catálogos (administración)** `GET` de listados y `count` de áreas, datasets, categorías y `diagnostic-category-datasets`; todos los `POST/PUT/DELETE` de `medical-diagnostics` (incl. `add/remove-sub-diagnostic`), `primitive-datums`, `medical-image-types` (incl. `evaluation-area`), `evaluation-areas`, `datasets`, `dataset-categories`, `diagnostic-category-datasets` | | | ✓ | |

Notas de la matriz:

- **Patient** queda con 10 rutas de ms-clasificator (las de ADR-014) + 8 de ms-security: `GET /api/users/?`, `PUT /api/users/?`, `PUT /api/users/?/password`, `GET /api/profiles/user/?`, `POST /api/profiles`, `PUT /api/profiles/?`, `POST /api/photos/upload`, `DELETE /api/photos/delete`. Hoy tiene 17; cambia: se agregan `GET/PUT /api/users/?` y `PUT /api/users/?/password` (seguros solo cuando exista `OwnershipPolicy`), y se quitan `GET /api/profiles`, `GET /api/profiles/?` y `DELETE /api/profiles/?`. **No asignar las rutas de usuario a `Patient` antes de desplegar la pertenencia.**
- El menú del front muestra secciones según `permissions-validation` de `GET /api/patients`, `/api/doctors`, `/api/evaluation-areas`, `/api/medical-diagnostics`, `/api/medical-image-types`, `/api/datasets`, `/api/users`, `/api/roles`, `/api/permissions`. Con esta matriz el doctor ve "Pacientes", "Diagnósticos CIE-10" y "Tipos de imagen"; si no se quiere que vea los catálogos en el menú, se le quitan los listados y se dejan solo las búsquedas puntuales (D-3).

### 5.4 Script de inicialización

Objetivo: poder levantar una base nueva (o migrar la configuración inicial) sin depender del estado actual de Atlas.

> **Cómo quedó (fase 6):** en [`docker/init/`](../../docker/init/README.md), con [ADR-010](../adr/ADR-010-roles-permisos-y-script-de-inicializacion.md) §6. Cambios respecto a esta propuesta: se corre a mano con `mongosh` (docker-compose no tiene un servicio de Mongo; la base es Atlas); los datos están en `permisos.json` y no dentro del script; el script borra solo los permisos listados en `retirados`; y `grant-admin.js` da `admin` a un usuario ya registrado, en lugar de crear un `Security Admin`.

- **Ubicación:** `ms-security/docker/init/mongo-init.js` (ejecutado por la imagen de Mongo en `docker-entrypoint-initdb.d`) y ejecutable a mano con `mongosh <uri> docker/init/mongo-init.js`.
- **Idempotente:** `updateOne(..., {upsert: true})` por clave natural — rol por `name`, permiso por `{url, method}`, `rolePermission` por `{role, permission}`. Correrlo dos veces no duplica nada; no borra permisos que no estén en el script (se reporta la diferencia).
- **Fuente única:** la matriz de la sección 5.3 se expresa como datos en el script (lista de permisos y, por rol, la lista de permisos que recibe). Un cambio de permisos = cambio en el script + PR.
- **Ids estables:** los roles por defecto (`patient`, `doctor`) se buscan por nombre; `default.role.patient`/`default.role.doctor` dejan de ser ObjectIds en la configuración (ver D-7).
- **Sin usuarios ni contraseñas en el script.** El primer `Security Admin` se crea con un procedimiento aparte documentado (variable de entorno de un solo uso o comando manual), nunca con una contraseña versionada.
- **Verificación:** una prueba que lea el script (o la lista de permisos que exporta) y compruebe que cada permiso apunta a una ruta que existe en algún controlador, y que `Patient` no tiene rutas de escritura de ms-clasificator.
- Antes de escribirlo hay que **exportar los permisos actuales de Atlas** y compararlos con la matriz; las diferencias se deciden una por una.

---

## 6. Defense in Depth: controles por capa

| Capa | Control | Hallazgo |
|---|---|---|
| **Borde** (nginx, CORS) | Orígenes CORS explícitos por entorno (ya existe); límite de peticiones en `/api/public/security/**` (login, 2FA, reset, registro) en nginx o en un filtro propio | S-12 |
| **Autenticación** | Clave JWT desde configuración/secret, con rotación; vencimiento corto; el token debe corresponder a una `Session` activa y con 2FA superado; `logout` revoca | S-2, S-3 |
| | Código 2FA de 6 dígitos reales con `SecureRandom`, vencimiento y máximo de intentos por sesión | S-4 |
| | Token de reset de un solo uso y de alcance limitado: solo permite `PUT /api/users/{id}/password` del propio usuario | S-5 |
| | Registro público asigna siempre el rol por defecto del servidor (`Patient`); el cliente no elige rol | S-1 |
| | Usuarios OAuth sin contraseña utilizable para login manual | S-7 |
| **Autorización por ruta** (interceptor) | RBAC con permisos mínimos (sección 5); negar por defecto; coincidencia de rutas por patrón explícito | S-11 |
| **Pertenencia del dato** (servicios) | `OwnershipPolicy` en ms-security; `AccessPolicy` en ms-clasificator; recurso ajeno = no encontrado | P-1, P-3, P-6 |
| **Datos** | Hash de contraseña con sal y factor de costo; comparación en tiempo constante; DTOs sin contraseña ni tokens ni códigos | S-6, P-2, S-9 |
| **Entre servicios** | `secretKey` desde secreto, comparado en tiempo constante; endpoints internos fuera del alcance del front (nginx no los publica) | S-10 |
| **Registro y auditoría** | Logger sin secretos. Registrar inicio de sesión, fallos, cambios de contraseña, asignación de roles y permisos (quién, cuándo, sobre quién) queda como mejora futura (sección 10) | S-8 |
| **Secretos y configuración** | Credenciales de Atlas rotadas en el despliegue (ya planeado); `application.properties` fuera del repo (ya); valores por defecto inseguros eliminados de los archivos versionados | — |

---

## 7. Contratos que hay que preservar

Cambiar cualquiera de estos requiere ADR y PR coordinado con el consumidor.

**ms-clasificator** (`MsSecurityIdentityProvider`, `SecurityInterceptor`): ver 7.1.

**Front** (`demo-angular-nuevo/src/app/services/ms-security/**`, `profile-service.ts`):
- `/api/public/security/`: `register`, `login`, `login/oauth/{google|github|microsoft}`, `validateCode2FA`, `logout`, `reset-password`, `get-temporal-session`, `permissions-validation`.
- CRUD de `users`, `profiles`, `photos`, `roles`, `permissions`, `role-permission`, `user-role`, `sessions`.
- Cambios ya decididos: `PUT /api/users/{id}` deja de cambiar la contraseña; se agrega `PUT /api/users/{id}/password`; las respuestas dejan de traer `password`. `RegisterRequest.defaultRoleId` se ignora (S-1).

### 7.1 Interacción con ms-clasificator: impacto mínimo

**Objetivo:** que ms-clasificator siga funcionando sin cambios de código durante y después del refactor.

**Conclusión: es muy posible.** La interacción es estrecha y está bien delimitada; casi todo el refactor ocurre detrás de ella. Solo hay una excepción necesaria (punto 4.3 / D-9) y unas pocas condiciones que ms-security debe respetar.

#### Superficie de contacto (verificada en el código de ambos servicios, 2026-12-08)

| Dirección | Punto | Qué usa ms-clasificator / ms-security | Dónde |
|---|---|---|---|
| clasificator → security | `POST /api/public/security/authorize` | Cuerpo `{url, method}` + `Authorization` del usuario; lee `data.allowed` (booleano obligatorio), `data.userId`, `data.roles` y `message`. Una respuesta distinta de `200` o ilegible = ms-security caído → `503` (ADR-009) | `MsSecurityIdentityProvider.authorize` |
| clasificator → security | `GET getway/security/api/{userId}/exist` | Alta de doctor/paciente | `existsUser` |
| clasificator → security | `POST getway/security/api/{userId}/assign-role/{doctor\|patient}` | Asignar rol por **clave**, no por id | `assignDefaultRole` |
| clasificator → security | `GET getway/security/api/get-name/{userId}`, `get-email/{userId}` | Nombre y correo para mostrar | `getUserInfo` |
| clasificator → security | Header `secretKey` en las 4 anteriores | Valor compartido `ms.secret.key` | `buildRequestEntity` |
| clasificator → security (implícito) | Nombre del rol **`admin`** | `Actor.ADMIN_ROLE = "admin"`, comparación **exacta** (distingue mayúsculas) | `Actor.isAdmin` |
| clasificator → security (implícito) | Permisos de las rutas de ms-clasificator | Datos en la colección `permission`/`rolePermission` de ms-security | Atlas |
| clasificator → security (implícito) | JWT | ms-clasificator **no** valida el token: lo reenvía a `authorize`. El formato y la clave del JWT le son indiferentes | — |
| security → clasificator | `GET /api/public/internal/exist-relation/{userId}` | ms-security impide borrar un usuario ligado a doctor/paciente | `ClasificatorService.existRelation` |

`getway/security/api/user/email/{email}` y `user-exist/email/{email}` **no** los usa ms-clasificator (solo están en el código del front, con otra ruta; ver S-13).

#### Qué del plan no toca a ms-clasificator

- Paquetes por feature, DTOs, `GlobalExceptionHandler`, puertos, división de `SecurityService` (fases 2–3): internos, siempre que las rutas y el formato de las 5 respuestas de arriba no cambien (incluido el nombre `getway`, con su error ortográfico).
- Pertenencia de usuarios y perfiles (fase 4): rutas que ms-clasificator no usa.
- Clave JWT estable, revocación al cerrar sesión, 2FA, reset, hash de contraseñas (fase 5): ms-clasificator recibe el resultado por `authorize`. Un token revocado llega como `userId: null` → `401`, que ms-clasificator ya maneja.
- Coincidencia de permisos por patrón (D-5): ms-clasificator envía la URL real; cómo se compara es interno de ms-security. Solo cambian **datos** (los permisos), que migra el script.
- Roles por nombre en configuración (D-7): `assign-role` ya recibe la clave `doctor`/`patient`.

#### Condiciones que ms-security debe respetar

1. **`authorize` no cambia de contrato:** ruta pública, siempre `200`, `data: {allowed, userId, roles}` con `userId` presente (aunque sea `null`) y roles como nombres. Cualquier campo nuevo es aditivo.
2. **El rol `admin` conserva exactamente ese nombre.** Si D-1 separa funciones, `admin` sigue siendo el administrador de ms-clasificator; no se renombra a `Admin` ni `ADMIN`.
3. **Las rutas `getway/security/api/**` y sus respuestas se conservan** (mismo `ApiResponse`, mismos `401` por `secretKey` inválida y `404` por no encontrado), aunque internamente pasen al feature `integration`.
4. **Los permisos de las rutas de ms-clasificator se migran sin huecos:** el script de inicialización reproduce la matriz 5.3 y se concilia con Atlas antes de desplegar. Un permiso faltante se ve en ms-clasificator como `403`.
5. **Sin límite de peticiones sobre `authorize` ni `getway/**`**: ms-clasificator llama a `authorize` en cada petición. Los límites de S-12 aplican a login, 2FA, reset y registro, no a estas rutas.
6. **`authorize` sigue siendo barato:** si la revocación (S-3) agrega una consulta de sesión, debe ser una lectura por índice; ms-clasificator suma esa latencia a cada petición.
7. **Mismo `ms.secret.key`** en los dos servicios. Rotarlo es un cambio de configuración coordinado en el despliegue, no de código.

#### Excepciones: lo que sí requiere a ms-clasificator

| Cambio | Por qué | Impacto en ms-clasificator |
|---|---|---|
| Cerrar `POST /api/public/internal/register/doctor\|patient` (prioridad 2, D-9) | Es un hueco de ms-clasificator, no de ms-security; permite escalar privilegios | Cambio de código en ms-clasificator y en el registro del front. Inevitable si se quiere cerrar la escalada |
| Proteger `exist-relation/**` con `secretKey` (opcional, parte de D-9) | Fuga menor | ms-clasificator exige el header; ms-security debe enviarlo en `ClasificatorService` (cambio del lado de ms-security, coordinado) |
| Endurecer la comparación de `secretKey` (S-10) | Tiempo constante | Ninguno si el valor no cambia |

Si el equipo decide cambiar algo de las condiciones 1–3 (por ejemplo, renombrar `getway` o versionar `authorize`), se hace con ADR en ambos repositorios y conviviendo un tiempo la ruta vieja y la nueva.

#### Cómo se garantiza

- **Pruebas de contrato en ms-security** (fase 1) para `authorize` (`AuthorizeControllerTest`) y para las 4 rutas de `getway` usadas (`InternalControllerContractTest`): rutas, `secretKey` inválida → `401`, forma del `ApiResponse`. Deben pasar sin cambios en cada fase.
- **Prueba de nombre de rol:** el script de inicialización crea `admin` con ese nombre exacto.
- **Prueba integrada antes de cada despliegue:** con ms-clasificator sin cambios, recorrer login → cola del doctor → visor del paciente → alta de doctor.

---

## 8. Decisiones abiertas

| # | Pregunta | Recomendación |
|---|---|---|
| D-1 | ¿`admin` administra también ms-security o solo `Security Admin`? | Separar funciones: `admin` = ms-clasificator, `Security Admin` = ms-security. Ambos pasan la regla de pertenencia de usuarios y perfiles (ya acordado) |
| D-2 | ¿El doctor puede borrar pacientes e historias clínicas? | No: solo `admin`. El doctor corrige datos clínicos y diagnósticos de la visita |
| D-3 | ¿El doctor ve los catálogos en el menú (listados) o solo las búsquedas que usa al atender? | Darle los listados de lectura; no las escrituras |
| D-4 | Algoritmo de hash de contraseñas | PBKDF2 (`javax.crypto`, incluido en el JDK, sin dependencias) con sal por usuario; migración: re-hash en el siguiente login exitoso. Alternativa BCrypt vía `spring-security-crypto` requiere aprobar la dependencia (ADR de dependencias) |
| D-5 | Coincidencia de permisos: ¿seguir con regex `→ ?` o usar patrones de Spring (`PathPattern`, p. ej. `/api/patients/document/{document}`)? | Patrones de Spring (incluidos en Spring Web): un permiso por ruta real, `me` y documentos sin casos especiales. Requiere migrar los permisos con el script **Decidido:** opción B, coincidencia propia por tramos con un solo hueco `{id}` ([ADR-013](../adr/ADR-013-coincidencia-de-permisos-por-patron.md)), en lugar de `PathPattern`. |
| D-6 | Recurso ajeno en ms-security: ¿`404` (como ms-clasificator) o `403`? | `404` con el mismo mensaje que un id inexistente |
| D-7 | Roles por defecto en configuración: ¿ObjectId o nombre? | Nombre (`patient`, `doctor`), resuelto en el arranque; el script garantiza que existan **Decidido:** por nombre, buscado en cada uso; al arrancar solo se comprueba que existan los roles del sistema ([ADR-010](../adr/ADR-010-roles-permisos-y-script-de-inicializacion.md) §5). |
| D-8 | Rama de integración del refactor | Igual que ms-clasificator: una rama de integración (p. ej. `feat/re-estructuracion`) de la que salen `refactor/…`, `feat/…`, `fix/…`, `docs/…`, `test/…`; `main` se actualiza al final |
| D-9 | Corrección de los registros públicos de ms-clasificator (4.3) | Decisión conjunta con ms-clasificator; propuesta: el vínculo doctor/paciente se crea con el token del propio usuario o lo orquesta ms-security por el canal interno **Decidido:** ms-security crea el paciente por el canal interno y ms-clasificator cierra sus registros públicos ([ADR-016](../adr/ADR-016-registros-publicos-de-ms-clasificator.md)). |
| D-10 | Errores inesperados (`500`): ¿se deja el cuerpo por defecto de Spring o se responde `ApiResponse`? **Pendiente con el front**: hay que confirmar si lee el cuerpo de los `500` (fase 2, `refactor/fase-2-errores`, dejó el `GlobalExceptionHandler` sin manejador genérico) | Un manejador genérico que registre el error y responda `500` con `ApiResponse` (`success:false`, mensaje genérico, sin detalles internos), si el front no depende del cuerpo actual **Decidido:** manejador genérico con `ApiResponse` y mensaje genérico ([ADR-024](../adr/ADR-024-errores-inesperados.md), `fix/d10-errores-inesperados`). |

---

## 9. Fases propuestas

Cada fase es una o varias ramas con PR (base: la rama de integración, D-8). Ninguna mezcla refactor con cambio de comportamiento salvo las marcadas como corrección.

Lo que un PR no puede probar de forma automática (servicios externos, front, Atlas, Docker) se anotó en una lista de pruebas manuales dentro del mismo PR, y su descripción lo repitió en "Verificación manual sugerida". Esas pruebas se recorrieron al final del refactor; la evidencia está en [pruebas/](pruebas/). La lista se retiró en la entrega final.

Lo que obliga a cambiar el front, ms-clasificator o la infraestructura (nginx, docker-compose) se anotó en una lista de integración, también dentro del mismo PR. Esos cambios se aplicaron al final en cada repositorio, y la lista se retiró en la entrega final.

| Fase | Contenido | Tipo |
|---|---|---|
| 0 | ADR 001–007 (proceso y arquitectura) y este plan | docs |
| 1 | Pruebas de caracterización de los servicios y del interceptor (fijan el comportamiento actual; hallazgos marcados `BUG CONOCIDO`); confirmar con pruebas los hallazgos "a confirmar"; pruebas de contrato de las rutas que usa ms-clasificator (7.1) | test |
| 2 | Paquetes por feature, `GlobalExceptionHandler`, inyección por constructor, logger sin secretos (S-8). Los DTOs pasan a la fase 4 (ADR-009) | refactor |
| 3 | Puertos de persistencia y de servicios externos (DIP); división de `SecurityService` (SRP) | refactor |
| 4 | Pertenencia y contraseña (sección 4.1, ADR-008/009) + cambio del front | fix |
| 5 | Autenticación: S-1, S-2, S-3, S-4, S-5, S-6, S-7 (cada uno con su ADR) | fix |
| 6 | Permisos: D-5, script de inicialización, exportar y conciliar Atlas, asignar la matriz | feat |
| 7 | Endurecimiento: límites de intentos, `secretKey`, sesiones sin secretos, dueño de las fotos (P-7), `logout` con token (S-16) | fix |

Orden sugerido para reducir riesgo pronto: la fase 4 y S-1 pueden adelantarse justo después de la fase 1 si el equipo lo decide, porque son los huecos explotables con los permisos actuales.

### Criterios de terminado del refactor

- Ninguna clase de `application` importa Spring Web, Spring Data, Mongo, JJWT ni Firebase.
- Ninguna respuesta JSON contiene `password`, tokens de otras sesiones ni códigos 2FA (prueba automática).
- Pruebas que muestran que un usuario no puede leer ni modificar el usuario, el perfil ni la foto de otro, y que un administrador sí.
- Base nueva levantada solo con el script de inicialización y funcionando con el front y ms-clasificator.
- Todos los cambios de integración en el front, ms-clasificator y la infraestructura hechos o descartados con su motivo.
- Todas las pruebas manuales en `OK`, o con su bug anotado y decidido ([evidencia](pruebas/)).
- Cada decisión de este documento tiene su ADR `Aceptado`.

## 10. Mejoras futuras

Fuera del alcance de este refactor. Se retoman con su propio ADR o actualizando el que se indica.

| Mejora | Origen | Por qué se aplaza | Opciones si se retoma |
|---|---|---|---|
| Auditoría de eventos de seguridad: inicio de sesión correcto y fallido, 2FA fallido, cambio de contraseña, asignación y retiro de roles, cambios de permisos (quién, cuándo, sobre quién, resultado) | S-8, [ADR-015](../adr/ADR-015-endurecimiento.md) | Decisión del 2026-12-09: el registro sin secretos cubre la necesidad actual y no se quiere un sistema de trazabilidad en este proyecto | Un puerto `AuditTrail` con uno de estos adaptadores: logger `AUDIT` a un archivo `audit.log` con rotación y volumen en el `docker-compose.yml`, o colección `auditLog` en Mongo con índice TTL y acceso restringido |
| Corregir la ruta `getway/security/api/**` a `gateway/security/api/**` (error ortográfico) | [ADR-002](../adr/ADR-002-convencion-de-nombres-y-paquetes.md); sección 7.1, condición 3 | Decisión del 2026-12-11: ms-clasificator llama a esa ruta, así que cambiarla rompe la integración si no se coordina. En la fase 3 solo se corrigen los nombres de clase (`InternalController`, `InternalService`) | ADR en ambos repositorios. ms-security publica las dos rutas a la vez durante una transición; ms-clasificator pasa a `gateway`; se actualiza nginx (que no debe publicar ninguna de las dos hacia afuera, S-10) y, cuando nadie llame a `getway`, se elimina. Las pruebas de contrato cubren las dos rutas mientras convivan |
| Búsqueda de paciente por documento que reciba solo el número, en lugar de `CC{id}` y `TI{id}` (un permiso por tipo) | [ADR-013](../adr/ADR-013-coincidencia-de-permisos-por-patron.md), opción B | Decisión del 2026-12-12: se retoma más adelante; cambia la ruta en ms-clasificator y en el front | Ruta `/api/patients/document/{tipo}/{número}` o parámetro de consulta, con su permiso único |
| Proteger `exist-relation-doctor`, `exist-relation-patient` y `exists-doctor-in-area` de ms-clasificator (hoy públicas: revelan si un `userId` es doctor o paciente) | [ADR-016](../adr/ADR-016-registros-publicos-de-ms-clasificator.md), punto 5 | Las llama el front sin secreto; cerrarlas pide cambiar el panel y la clasificación | Rutas protegidas por token con la regla de pertenencia de ms-clasificator (`/api/patients/me`, `/api/doctors/me`) |
| Tiempo máximo de lectura del driver de Mongo (`timeoutMS` o `socketTimeoutMS` en la URI) | Z-22 ([evidencia](pruebas/etapa6-docker.md)) | Si Atlas deja de responder con una conexión ya abierta, la petición espera sin límite; no afecta al uso normal | Agregar `timeoutMS` a `spring.mongodb.uri` con un valor medido (por ejemplo, 10 s) y probar Z-22 otra vez |
