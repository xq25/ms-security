# ADR-007: Puertos hacia servicios externos y manejo de sus errores

- **Estado:** Aceptado
- **Fecha:** 2026-12-08
- **Área:** Arquitectura
- **Equivale a:** ms-clasificator ADR-009 y ADR-012

## Contexto
Los servicios usan directamente JJWT (`JwtService`), Firebase Admin (`FirebaseAuthService`), `RestTemplate` hacia ms-notifications (`NotificationService`), hacia reCAPTCHA (`CaptchaService`) y hacia ms-clasificator (`ClasificatorService`). Cada uno maneja los fallos a su manera, y los servicios de aplicación dependen de esas clases concretas.

## Decisión

### 1. Puertos
| Puerto (`application/port/out`) | Feature | Adaptador (`infrastructure/...`) | Reemplaza a |
|---|---|---|---|
| `TokenIssuer` / `TokenVerifier` | `auth` | `jwt/JjwtTokenAdapter` (una sola clase implementa los dos: comparten la clave de firma) | `JwtService` |
| `SecondFactorCodeGenerator` | `auth` | `crypto/SecureRandomCodeGenerator` | `JwtService.generateCode2FA` |
| `PasswordHasher` (`hash`, `matches`, `needsRehash` desde la fase 5) | `auth` | `crypto/Sha256PasswordHasher` en la fase 3; `crypto/Pbkdf2PasswordHasher` en la fase 5 ([ADR-012](ADR-012-hash-de-contrasenas.md)) | `EncryptionService` |
| `ExternalIdentityVerifier` | `auth` | `firebase/FirebaseIdentityVerifier` | `FirebaseAuthService` |
| `NotificationSender` | `auth` | `http/MsNotificationsSender` | `NotificationService` |
| `CaptchaVerifier` | `auth` | `http/RecaptchaVerifier` | `CaptchaService` |
| `PhotoStorage` (recibe `PhotoUpload`, tipo propio) | `user` | `storage/LocalPhotoStorage` | `PhotoStorageService` |
| `ClinicalRelationChecker` | `user` | `http/MsClasificatorClient` (en `integration`) | `ClasificatorService` |
| `CurrentActor` | `access` | `platform/security/RequestCurrentActor` | `ValidatorsService.getUser(request)` |

- Los puertos usan tipos propios: nada de `RestTemplate`, `HttpServletRequest`, `MultipartFile`, `Claims` ni `FirebaseToken` en `application`.
- El cliente hacia ms-notifications es HTTP (no SMTP directo); el plan decía `SmtpNotificationSender` y se corrige aquí.

### 2. Errores
- El adaptador detecta el fallo y lanza una excepción propia del puerto; nunca devuelve `null` ni datos incompletos.
- Se distinguen dos casos:
  - **El servicio externo no está disponible** (red, error HTTP, respuesta ilegible): `ExternalServiceException` → **503**.
  - **El servicio responde que no** (captcha inválido, token de Firebase inválido): excepción de dominio → **400** o **401**, según el caso.
- La traducción a HTTP se hace una sola vez, en `shared/GlobalExceptionHandler`, con `ApiResponse`.
- **Reglas de ms-notifications** (decisión del 2026-12-09). Del envío de correo dependen el segundo factor y la recuperación de contraseña:
  - **Login (código 2FA):** si el correo no se puede enviar, responde **503** y la sesión pendiente que se creó **se borra**. Antes respondía `200` y el usuario esperaba un código que nunca llegaba.
    - *Corrección del 2026-12-11:* decía "queda invalidada". Invalidar es poner `active=false`, pero la sesión pendiente ya está inactiva y `VerifySecondFactor` la activa con el código correcto sin mirar su estado; sin límite de intentos (S-4) el código se podría adivinar. Borrarla cumple la intención.
  - **Recuperar contraseña:** responde **siempre** el mismo `200` genérico, aunque el envío falle. Solo se envía si el correo existe, así que un `503` revelaría qué correos están registrados (enumeración de cuentas). El fallo solo se registra en el log.
  - **Correo de bienvenida del registro:** su fallo no hace fallar el registro; solo se registra.
- **Momento del cambio:** estas reglas, junto con captcha, Firebase y ms-clasificator, se aplican en la rama `fix/servicios-externos-503`, justo después de la fase 3. La fase 3 mantiene el comportamiento actual.
- **Qué cuenta como "no disponible"** en cada adaptador (aplicado en `fix/servicios-externos-503`):
  - **reCAPTCHA:** error de red o HTTP, o una respuesta sin `success` o sin `score` → 503. `success:false` o `score < 0.5` → 401 (como antes).
  - **Firebase:** `CERTIFICATE_FETCH_FAILED` (no se pueden descargar las claves públicas de Google) o Firebase sin inicializar → 503. Token inválido, vencido, revocado o vacío → 401 (como antes).
  - **ms-notifications:** error de red o HTTP → `ExternalServiceException`; cada caso de uso aplica la regla de arriba.
  - **ms-clasificator:** error de red o HTTP (incluido un 404 por ruta mal configurada) o respuesta sin cuerpo → 503 en el borrado (B-1).
- **Regla de borrado de usuario:** si ms-clasificator no responde a `exist-relation`, el borrado **falla** (503). No se borra un usuario sin saber si tiene relación clínica.
- Donde este contrato cambia el comportamiento actual, el cambio se aplica en una rama `fix/` con su prueba de caracterización modificada ([ADR-005](ADR-005-estrategia-de-pruebas.md)), no dentro del refactor.

### 3. `CurrentActor`
- El `SecurityInterceptor` resuelve el usuario del token una sola vez y lo deja en la petición.
- Los servicios obtienen `userId` y roles desde el puerto `CurrentActor`, no leyendo la cabecera.
- **Momento** (decisión del 2026-12-11): `CurrentActor` se crea en la **fase 4**, junto a `OwnershipPolicy`, su primer consumidor ([ADR-008](ADR-008-pertenencia-de-usuarios-y-perfiles.md)). Ningún servicio lo necesita antes. Aplicado en `fix/fase-4-pertenencia`: el puerto y su tipo `Actor` están en `access/application/port/out`, y el adaptador `platform/security/RequestCurrentActor` lee el atributo que deja el interceptor.
- **Fase 3** (`refactor/fase-3-autorizacion`): `ValidatorsService` pasa a `access/application/AuthorizationService.evaluate(token, url, método)`, sin `HttpServletRequest`. La cabecera `Authorization` se lee una sola vez, en `shared/api/BearerToken` (no en `platform`, para que `access/api` no dependa de `platform`). `permissions-validation` y `authorize` pasan a `access/api/AuthorizeController` con las mismas rutas y respuestas. Como son rutas públicas (el interceptor no corre en ellas), leen el token con `BearerToken` y no a través de `CurrentActor`.

## Alternativas consideradas
- **Mantener las clases concretas en `application`.** Se descarta: incumple [ADR-001](ADR-001-arquitectura-hexagonal-por-feature.md) y obliga a simular clases HTTP en las pruebas.

## Consecuencias
- Cambiar de librería de JWT, de proveedor OAuth o de servicio de correo solo requiere un adaptador.
- El mismo fallo produce siempre la misma respuesta.
- Agregar un servicio externo implica: puerto, adaptador, excepción propia y su traducción en el `GlobalExceptionHandler`.
