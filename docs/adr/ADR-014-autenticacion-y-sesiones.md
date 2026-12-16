# ADR-014: Autenticación y sesiones

- **Estado:** Aceptado
- **Fecha:** 2026-12-08
- **Área:** Seguridad
- **Cierra:** S-1, S-2, S-3, S-4, S-5 y S-7 del [plan](../refactor/PLAN-REFACTOR.md)

## Contexto
Hallazgos de autenticación, todos en `SecurityService`, `JwtService` y `ValidatorsService`. S-3 y S-7 están "a confirmar": se confirman con una prueba antes de corregirlos ([ADR-005](ADR-005-estrategia-de-pruebas.md)).

## Decisión

### S-1. El cliente no elige rol en el registro
- `POST /api/public/security/register` asigna siempre el rol `patient` ([ADR-010](ADR-010-roles-permisos-y-script-de-inicializacion.md)).
- `RegisterRequest.defaultRoleId` se acepta y se ignora, para no romper al front; se quita del front después.

### S-2. Clave JWT estable
- La clave sale de la configuración (`jwt.secret`, desde variable de entorno o secreto del despliegue), con al menos 64 bytes para HS512.
- Si falta o es corta, el servicio **no arranca**. Se elimina `Keys.secretKeyFor(HS512)`.
- Rotarla es un cambio de configuración en el despliegue (cierra todas las sesiones).

### S-3. El token corresponde a una sesión viva
- El JWT lleva el id de su sesión (`sid`).
- Al validar el token se comprueba que la sesión exista, haya superado el 2FA y no esté cerrada. Es una lectura por índice (plan, 7.1, condición 6).
- `logout` cierra la sesión: el token deja de servir aunque no haya vencido.
- Para ms-clasificator, un token revocado llega en `authorize` como `userId: null` y lo responde con `401`, como hoy.

### S-4. Segundo factor
- Código de 6 dígitos reales (`000000`–`999999`) con `SecureRandom`.
- Vence a los 5 minutos, comprobado en el servidor.
- Máximo 5 intentos por sesión; al superarlos la sesión se invalida y hay que iniciar sesión de nuevo.

### S-5. El token de reset no es una sesión completa
- El token del correo es de un solo uso y tiene alcance `password-reset`.
- `get-temporal-session` conserva su ruta, pero devuelve una sesión que **solo** permite `PUT /api/users/{id}/password` del propio usuario ([ADR-009](ADR-009-la-contrasena-nunca-sale.md)); cualquier otra ruta responde `401`.
- Al cambiar la contraseña el token se consume.

### S-7. Usuarios OAuth sin contraseña utilizable
- Un usuario creado por OAuth no tiene contraseña que sirva para el login manual.
- Las cuentas que hoy tienen el hash de `"OAUTH_USER"` se tratan igual: el login manual se rechaza con el mismo mensaje genérico que una contraseña incorrecta. Se detectan en el login, sin script.
- Si el usuario quiere login manual, usa "olvidé mi contraseña".
- *Modificado por [ADR-027](ADR-027-registro-por-oauth.md): el login OAuth ya no crea el usuario; si el correo no existe, pide completar el registro de paciente.*

## Implementación (fase 5, aprobada el 2026-12-11)
Seis ramas, en este orden:

| # | Rama | Cierra | Depende de |
|---|---|---|---|
| 1 | `fix/s2-clave-jwt` | S-2 | — |
| 2 | `fix/s6-pbkdf2` | S-6 ([ADR-012](ADR-012-hash-de-contrasenas.md)) | — |
| 3 | `fix/s7-oauth-sin-contrasena` | S-7 | 2 |
| 4 | `fix/s4-segundo-factor` | S-4 | — |
| 5 | `fix/s3-token-con-sesion` | S-3 | 1 |
| 6 | `fix/s5-reset-limitado` | S-5 | 5 |

**Decisiones del 2026-12-11:**
- **El registro sigue creando una sesión activa sin 2FA** (riesgo aceptado). El front la usa justo después de registrarse: entra al dashboard y llama a `register/patient` de ms-clasificator. Es la cuenta recién creada por la misma persona, así que el segundo factor no protege nada nuevo. S-3 sí exige que el token corresponda a esa sesión.
- **Mensajes de S-4**, todos con `401`: código incorrecto "Código 2FA inválido" (como hoy); código vencido "El código 2FA expiró. Inicia sesión de nuevo."; quinto intento fallido "Demasiados intentos. Inicia sesión de nuevo.". En los dos últimos casos la sesión pendiente se borra. El front debe mostrar `message` y volver al login.
- **Hallazgo S-16** (`logout` cierra una sesión ajena con solo su id) queda para la fase 7 ([ADR-015](ADR-015-endurecimiento.md)).

**S-2 (`fix/s2-clave-jwt`):** `JjwtTokenAdapter` firma con `Keys.hmacShaKeyFor(jwt.secret)`. Si `jwt.secret` falta o tiene menos de 64 bytes en UTF-8, el constructor lanza `IllegalStateException` y Spring no arranca; el mensaje nombra la variable `JWT_SECRET`. En Docker se configura con esa variable (I-4 de la integración del refactor).

**S-7 (`fix/s7-oauth-sin-contrasena`):**
- `LoginOAuth` crea los usuarios nuevos con `UserService.createWithoutPassword`, que guarda `password: null`.
- `Login` rechaza, con la misma respuesta y el mismo costo que una contraseña incorrecta:
  - un usuario sin contraseña;
  - la contraseña `"OAUTH_USER"`, para cualquier cuenta. Así se cubren las cuentas OAuth viejas sin script, tanto con hash SHA-256 como PBKDF2. Una cuenta manual cuya contraseña real fuera esa cadena tampoco entra; usa "olvidé mi contraseña".
- El reset sí le pone contraseña a un usuario OAuth, que desde entonces también puede usar el login manual.

**S-4 (`fix/s4-segundo-factor`):**
- **Código:** `SecureRandomCodeGenerator` usa `nextInt(1_000_000)`.
- **Campos nuevos en `Session`:** `code2FAExpiration` y `failedAttempts`. No salen en `SessionResponse`.
- **Vencimiento:** `SessionStarter` fija el vencimiento en `auth.second-factor.expiration-ms`, 300 000 por defecto. El correo dice los minutos que salen de esa configuración.
- **`VerifySecondFactor`:**
  - Ignora las sesiones ya activas.
  - Trata como vencida una sesión pendiente sin vencimiento, creada antes de esta rama.
  - Compara el código en tiempo constante.
  - Al activar la sesión borra el código, que no sirve una segunda vez.
- **Respuestas:**
  - Código incorrecto: devuelve vacío, el controlador responde 401 "Código 2FA inválido" y el intento se cuenta.
  - Código vencido o quinto intento fallido: borra la sesión pendiente y lanza `UnauthorizedException`, nueva en `shared/domain/exception` y que responde 401 en `GlobalExceptionHandler`.
- **Límite:** peticiones simultáneas podrían superar los 5 intentos por poco, porque el contador no es atómico. El límite de peticiones por IP es S-12 (fase 7).

**S-3 (`fix/s3-token-con-sesion`):**
- **Emisión:**
  - `TokenIssuer.issue(user, sessionId)` agrega el claim `sid`. `TokenVerifier.sessionIdFrom` lo lee.
  - `SessionStarter` guarda primero la sesión, para tener su id, y después emite el token y lo guarda en ella. Son dos escrituras por login.
- **Validación:** `AuthorizationService.resolveUser` exige que la sesión del `sid`:
  - exista;
  - esté activa (2FA superado y sin logout);
  - guarde ese mismo token.

  Es una lectura por `_id`. Si falla, la decisión es `INVALID_TOKEN`: 401 en el interceptor, y `userId: null` para ms-clasificator.
- **Logout:** ya revoca el token.
- **Tokens anteriores a esta rama:** no llevan `sid` y dejan de servir; todos inician sesión de nuevo. El front ya responde a un 401 cerrando la sesión.
- **Hueco temporal hasta `fix/s5-reset-limitado` (ya cerrado):** la sesión de `get-temporal-session` guarda el token del correo, que no lleva `sid`, así que ese token no pasa la autorización y el reset no puede cambiar la contraseña. S-5 lo reemplaza por una sesión con su propio token. El reset ya estaba bloqueado por F-3, y la rama base no pasa a `main` hasta cerrar la fase.

**S-5 (`fix/s5-reset-limitado`):**
- **Enlace del correo:** `TokenIssuer.issuePasswordResetLink` emite un token con:
  - claim `scope: password-reset`;
  - un `jti` aleatorio (UUID) de un solo uso;
  - sin `sid`, así que no sirve como token de acceso.
- **`get-temporal-session`:**
  - Acepta solo un token con ese alcance (`TokenVerifier.passwordResetIdFrom`).
  - Rechaza el enlace si ya hay una sesión con ese `jti` (`Session.resetTokenId`, consulta `existsByResetTokenId`).
  - Rechaza el enlace si el usuario ya no existe; antes creaba una sesión sin usuario.
  - Si lo acepta, `SessionStarter.startPasswordReset` crea una sesión activa con `scope: password-reset` y un token propio con su `sid`, que vence en `rest.expiration` (5 minutos). La ruta y la respuesta no cambian para el front.
- **Autorización:** en una sesión de reset, `AuthorizationService` solo concede `PUT /api/users/{propio}/password`, sin consultar permisos ni roles. Cualquier otra ruta, incluido `authorize` de ms-clasificator, responde como token inválido (401). Por eso **el reset no depende de I-3**: el permiso solo lo necesitan las sesiones completas, por ejemplo para cambiar la contraseña desde el perfil.
- **`Actor`** gana `sessionId` y `scope`; el de reset no lleva roles. `UserService.changePassword` cierra la sesión de reset después de cambiar la contraseña.
- **Límite:** dos clics simultáneos en el mismo enlace podrían abrir dos sesiones, porque no hay índice único sobre `resetTokenId`. Cada una sigue limitada a la propia contraseña y vence a los 5 minutos.

## Alternativas consideradas
- **Tokens sin estado (sin consultar la sesión).** Más rápido, pero no permite revocar; se descarta para un servicio de identidad.
- **Mantener el reset como sesión completa.** Se descarta: un enlace de correo daría acceso a todo.

## Consecuencias
- Reiniciar el servicio ya no cierra las sesiones, y puede haber varias instancias.
- `authorize` agrega una lectura de sesión por petición.
- El front necesita usar la ruta nueva de contraseña en el reset (coordinado con [ADR-009](ADR-009-la-contrasena-nunca-sale.md)).
- Cada punto se implementa en su propia rama `fix/`.
