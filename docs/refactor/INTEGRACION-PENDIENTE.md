# Reintegración pendiente con el front, ms-clasificator e infraestructura

Cambios que hacen falta **fuera de ms-security** para que todo quede enlazado después del refactor. Se aplican al final, en un trabajo aparte que recorre los repositorios, en el orden de abajo. Lo que solo se prueba a mano está en [PRUEBAS-PENDIENTES.md](PRUEBAS-PENDIENTES.md).

## Contexto para quien haga la integración

- **Repositorios** (carpetas hermanas de `ms-security` en el entorno local):
  - Front: `xq25/Image_Clasificator`, carpeta `demo-angular-nuevo` (Angular).
  - ms-clasificator: `xq25/ms-clasificator`.
  - Infraestructura: `nginx/nginx.conf` y `docker-compose.yml`.
- **Contratos que no se tocan** sin ADR en ambos repositorios ([plan 7.1](PLAN-REFACTOR.md#71-interacción-con-ms-clasificator-impacto-mínimo)):
  - `POST /api/public/security/authorize` (cuerpo, `data.allowed`, `data.userId`, `data.roles`).
  - `getway/security/api/**` con la cabecera `secretKey`.
  - La forma de `ApiResponse`: `{success, message, data, timestamp}`.
- **Cuando una fila cambia un contrato,** las dos rutas, la vieja y la nueva, conviven hasta que nadie llame a la vieja.
- **Orden sugerido:**
  1. Lo que no depende de decisiones: I-1, F-1, F-2 y F-4.
  2. Lo que espera una fase de ms-security: F-3 y F-5.
  3. Lo que espera una decisión conjunta: C-1, C-2, C-3 y F-6.

## I-12. Límite de intentos en nginx

Va en `nginx/nginx.conf`, que nginx carga dentro de `http {}` (`conf.d/default.conf`). `limit_req_zone` va fuera del `server`; la `location` y la respuesta, dentro, antes de `location /api/security/`. La `location` con expresión regular tiene prioridad sobre la de prefijo, así que el resto de `/api/security/` no cambia.

```nginx
# Fuera de server {}: una zona por IP, 10 peticiones por minuto (ADR-015, S-12)
limit_req_zone $binary_remote_addr zone=auth:10m rate=10r/m;

server {
    # … lo de hoy …

    # Solo las rutas públicas de autenticación. Nunca authorize, permissions-validation ni getway:
    # ms-clasificator llama a authorize en cada petición.
    location ~ ^/api/security/api/public/security/(login|login/oauth/(google|github|microsoft)|validateCode2FA|reset-password|get-temporal-session|register)$ {
        limit_req        zone=auth burst=5 nodelay;
        limit_req_status 429;
        error_page       429 = @demasiados_intentos;

        rewrite ^/api/security/(.*)$ /$1 break;
        proxy_pass       http://ms-security:8080;
        proxy_set_header Authorization $http_authorization;
        proxy_set_header Host           $host;
        proxy_set_header X-Real-IP      $remote_addr;
    }

    # 429 con el formato ApiResponse, para que el front muestre el mensaje (F-13)
    location @demasiados_intentos {
        default_type application/json;
        charset      utf-8;
        return 429 '{"success":false,"message":"Demasiados intentos. Espera un momento e inténtalo de nuevo"}';
    }
}
```

## Cómo se mantiene

- Cada PR de ms-security que obligue a cambiar otro repositorio agrega su fila aquí, en el mismo PR. Lo mismo si encuentra algo roto del otro lado.
- **Estado en ms-security:** `Hecho (#PR)`, la fase que lo hará, o `No cambia` cuando el cambio es solo del otro lado.
- **Requisito:** lo que tiene que pasar antes de poder hacerlo (una fase, una decisión D-n, un ADR).
- **Estado:** `Pendiente`, `Hecho (repo#PR)` o `Descartado (motivo)`.

## Front

| # | Cambio en el front | Por qué (ms-security) | Estado en ms-security | Requisito | Estado |
|---|---|---|---|---|---|
| F-1 | Distinguir 503 de 401. Hoy el login muestra siempre "Credenciales incorrectas o captcha inválido" y OAuth "No se pudo autenticar con …" (`side-login.component.ts:112`, `:146`, `:178`, `:210`). Con 503 se muestra `error.error.message`. Lo mismo al borrar un usuario | Los servicios externos caídos responden 503 con mensaje propio ([ADR-007](../adr/ADR-007-puertos-hacia-servicios-externos.md)) | Hecho (#26) | — | Pendiente |
| F-2 | Quitar o corregir `security.ts:151` y `:159`, que llaman a `/api/public/security/user-exist/email/{email}` y `/user/email/{email}`: esas rutas no existen (están bajo `getway/security/api`, con `secretKey`, y no deben llamarse desde el navegador) | S-13 | No cambia | Confirmar si alguna pantalla las usa | Pendiente |
| F-3 | **Bloqueante para pasar a `main`.** El perfil deja de leer y reenviar `password` (`profile.component.ts:95`, `view/view.component.ts:81`; ya no llega en las respuestas). "Olvidé mi contraseña" (`forgot-password.component.ts:191`) usa `PUT /api/users/{id}/password` con `{"password": "..."}` en lugar de `PUT /api/users/{id}`, que ya no cambia la contraseña: sin este cambio el reset dice "¡Listo!" pero la contraseña sigue igual | P-4, P-5 ([ADR-008](../adr/ADR-008-pertenencia-de-usuarios-y-perfiles.md), [ADR-009](../adr/ADR-009-la-contrasena-nunca-sale.md)) | Hecho (`fix/fase-4-contrasena`) | I-3 | Pendiente |
| F-4 | Dejar de enviar `defaultRoleId` en el registro (`side-register.component.ts:225`, `RegisterRequest.ts`) y quitar `securityRoles.patientRole` del `environment` si nada más lo usa. Opcional: el servidor ya lo ignora | S-1 ([ADR-014](../adr/ADR-014-autenticacion-y-sesiones.md)) | Hecho (#16) | — | Pendiente |
| F-5 | Mostrar un mensaje genérico ante un 500, leyendo `ApiResponse.message` si ms-security pasa a responderlo | D-10 | Hecho (`fix/d10-errores-inesperados`, ADR-024): un 500 responde `ApiResponse` con mensaje genérico | Ninguno | Pendiente |
| F-6 | Registro de paciente en una sola petición: `POST /api/public/security/register` con `{user:{name,email,password}, patient:{document, dob:"yyyy-MM-dd", sex}}` (documento `CC` o `TI` con 6 a 11 dígitos). Pedir fecha de nacimiento y sexo en lugar de los años; quitar `registerPatient`, `registerDoctor` y `existRelation` de `internal-services.service.ts` y el segundo paso de `side-register`. Errores: 400 con el motivo (correo o documento repetido, datos inválidos) y 503 si ms-clasificator no responde; en los dos casos no queda nada creado y se puede reintentar | D-9 | Hecho (`feat/adr-016-registro-con-paciente`) | ADR-016; ms-clasificator `fix/adr-016-registro-interno` desplegado | Pendiente |
| F-7 | Los formularios de crear y editar paciente y doctor (`ms-clasificator/patient/list` y `doctor/list`, `getUsers` en las líneas 158, 220, 195 y 255) cargan `GET /api/users` para elegir el usuario. Ese listado ahora es solo para administradores: un no administrador recibe 404 y el formulario muestra "Error al cargar el catálogo de usuarios". Si un doctor debe crear pacientes, el front necesita otra forma de elegir el usuario (por ejemplo, buscarlo por correo con una ruta nueva) | ADR-008 | Hecho (`fix/fase-4-pertenencia`) | Decidir quién crea pacientes (matriz 5.3: hoy solo administradores tienen `GET /api/users`) | Pendiente |
| F-8 | Pantalla del 2FA (`validate2-fa.component.ts:74`): en el `error`, mostrar `err.error.message` en lugar de "No se pudo validar el código 2FA". Si el mensaje termina en "Inicia sesión de nuevo." (código vencido o demasiados intentos), borrar la sesión guardada y volver a `/auth/authentication/login`. Con "Código 2FA inválido" se queda en la pantalla para reintentar | S-4 ([ADR-014](../adr/ADR-014-autenticacion-y-sesiones.md)): hoy cualquier 401 se muestra como error genérico, y tras vencer o agotar intentos el usuario no sabe que debe volver a iniciar sesión | Hecho (`fix/s4-segundo-factor`) | — | Pendiente |
| F-9 | **Bloqueante para recuperar la contraseña.** `forgot-password.component.ts:103` guarda la sesión de `get-temporal-session` con `saveSession`, como un login: el menú y la cabecera piden `permissions-validation` y el perfil, reciben 401 (la sesión de reset solo puede `PUT /api/users/{propio}/password`) y el interceptor cierra la sesión. Guardar el token de reset aparte (sin `saveSession` ni `tokenSubject`) y usarlo solo para el `PUT` de F-3 | S-5 ([ADR-014](../adr/ADR-014-autenticacion-y-sesiones.md)); hallado en A-21 ([pruebas/auth.md](pruebas/auth.md)) | Hecho (`fix/s5-reset-limitado`) | F-3 | Pendiente |
| F-10 | Preguntar los permisos con la URL real, con sus ids (ADR-013: `?` ya no es un hueco). `clinicalRecords/list/list.component.ts:85-86`: `PUT`/`DELETE /api/clinical-records/{id de la historia}` en lugar de `/api/clinical-records/?`; `panel.component.ts:123`: `GET /api/image-diagnostics/doctor/{doctorId}` en lugar de `/doctor/?`; y el comentario de `PermissionRequirement` (`permission-check.service.ts:8`) pasa a "URL real, con los ids" | Un estándar para todo (ADR-013): el permiso se escribe `{id}` y la pregunta lleva la URL real. Mientras tanto esos botones de historias y la sección de clasificaciones del panel no aparecen | `feat/f6-permisos-por-patron` y `feat/f6-script-inicializacion` | Ninguno | Pendiente |
| F-11 | Pantalla de roles (`pages/ms-security/roles/list/list.component.ts`): validar el nombre como lo hace el servidor (`Validators.pattern('^[a-z0-9]+(-[a-z0-9]+)*$')`, minúsculas sin tildes ni espacios, con guiones entre palabras); en los `error` de crear, actualizar y borrar (líneas 234, 243 y 276), mostrar `err.error.message` en lugar del mensaje genérico; y no ofrecer borrar ni cambiar el nombre de `patient`, `doctor`, `admin`, `security-admin` y `catalog-admin` | ADR-010 §2 y §4, S-15: el servidor responde 400 a un nombre inválido y 409 a un repetido o a un rol del sistema. Hoy el formulario acepta `Médico Jefe` y el usuario solo ve "Error al crear rol" | `feat/f6-roles-del-sistema` | Ninguno | Pendiente |
| F-12 | Logout (`services/ms-security/security.ts:71`): leer `session.token` antes de borrar el `localStorage` y enviarlo en `Authorization: Bearer …` en el `PUT /api/public/security/logout` (hoy se borra primero y el interceptor ya no lo adjunta). El cuerpo `{id}` puede quedarse o quitarse | ADR-015, S-16: el logout cierra la sesión del token. Sin él responde 401 y la sesión sigue viva en el servidor hasta que vence el token (1 hora), aunque la pantalla salga igual | `fix/f7-sesiones` | Ninguno | Pendiente |
| F-13 | Login, OAuth, 2FA, registro y recuperar contraseña: ante un `429` mostrar `err.error.message` ("Demasiados intentos…"), no "Credenciales incorrectas". Se resuelve con F-1 si este lee el mensaje del servidor | ADR-015, S-12: nginx limita los intentos por IP (I-12) | `fix/f7-secreto-y-limites` | I-12 | Pendiente |

## ms-clasificator

| # | Cambio en ms-clasificator | Por qué (ms-security) | Estado en ms-security | Requisito | Estado |
|---|---|---|---|---|---|
| C-1 | Llamar a `gateway/security/api/**` en lugar de `getway/security/api/**` (error ortográfico) | [Plan, sección 10](PLAN-REFACTOR.md#10-mejoras-futuras) | Pendiente: publicar las dos rutas a la vez durante la transición | ADR en ambos repositorios; I-1 actualizado | Pendiente |
| C-2 | Cerrar `POST /api/public/internal/register/doctor` y `/register/patient` (públicos y sin `secretKey`: permiten ligar cualquier `userId` y pedir el rol `doctor`/`patient`) | D-9, plan 4.3 | Hecho en ms-security (`feat/adr-016-registro-con-paciente`): el registro crea el paciente por `POST /api/public/internal/patients` con `secretKey`. En ms-clasificator (`fix/adr-016-registro-interno`): se quitan `register/doctor` y `register/patient` y se agrega esa ruta | ADR-016 aceptado | En PR (las dos ramas) |
| C-3 | Exigir `secretKey` en `exist-relation/**` (opcional; hoy revela si un `userId` es doctor o paciente) | D-9, plan 4.3 | Hecho: `MsClasificatorClient` envía `secretKey` y ms-clasificator la exige (`fix/adr-016-registro-interno`). `exist-relation-doctor`, `exist-relation-patient` y `exists-doctor-in-area` siguen públicas porque las usa el front (mejora futura) | ADR-016 aceptado; desplegar ms-security antes que ms-clasificator | En PR (las dos ramas) |

## Infraestructura

| # | Cambio | Por qué (ms-security) | Estado en ms-security | Requisito | Estado |
|---|---|---|---|---|---|
| I-1 | `nginx.conf`: la `location /api/security/` reenvía todo, incluido `/api/security/getway/security/api/**`. Bloquear esa ruta hacia afuera (por ejemplo, `location /api/security/getway/ { return 404; }`); ms-clasificator la llama por la red interna de Docker. Si se hace C-1, bloquear también `gateway` | S-10, S-14 ([ADR-015](../adr/ADR-015-endurecimiento.md)) | `secretKey` obligatoria y comparada en tiempo constante (#17) | Confirmar que nada externo llama a `getway` | Pendiente |
| I-2 | Variable `FRONT_URL` en el `environment` de `ms-security` en `docker-compose.yml`, con la URL pública del front (por ejemplo, `https://…`). Sin ella, el perfil `docker` usa `http://localhost`. En local, `app.front.url` en `application.properties` es opcional (por defecto `http://localhost:4200`) | B-2: el enlace del correo de recuperar contraseña | `fix/f7-pendientes`: `app.front.url` desde la configuración | Para producción | Pendiente |
| I-3 | Dar de alta en Atlas el permiso `PUT /api/users/?/password` y asignarlo a `Patient`, `Doctor`, `admin` y `Security Admin` (matriz 5.3). Lo hará el script de inicialización de la fase 6; mientras tanto, a mano. Solo hace falta para el cambio desde una sesión completa (por ejemplo, el perfil): el reset no lo necesita desde `fix/s5-reset-limitado` (S-5) | ADR-009, [ADR-010](../adr/ADR-010-roles-permisos-y-script-de-inicializacion.md) | Ruta creada (`fix/fase-4-contrasena`) | — | Hecho en `ms-security-refactor` (2026-12-12, `test/pruebas-autorizacion`); pendiente en `db_security` si se sigue usando; desde `feat/f6-script-inicializacion` lo hace `docker/init/mongo-init.js` (como `PUT /api/users/{id}/password`) |
| I-4 | **Bloqueante para arrancar.** Agregar `JWT_SECRET: ${JWT_SECRET}` al `environment` de `ms-security` en `docker-compose.yml`, y `JWT_SECRET=` en `.env` y `.env.example` (generarlo con `openssl rand -base64 64`). En local, `jwt.secret` del `application.properties` (fuera de git) también necesita 64 caracteres o más: hoy vale `aaa` | S-2 ([ADR-014](../adr/ADR-014-autenticacion-y-sesiones.md)): sin la clave el servicio no arranca | Hecho (`fix/s2-clave-jwt`) | — | Aplicado en el entorno local (2026-12-12): `docker-compose.yml` y `.env` sin commit en el repositorio raíz |
| I-5 | `MONGO_DATABASE=ms-security-refactor` en `.env` (ms-security en Docker), mientras dure el refactor. Al final, decidir con qué base se queda | [ADR-017](../adr/ADR-017-base-de-datos-del-refactor.md) | Base copiada (2026-12-12); en local ya apunta a ella | — | Aplicado en el `.env` local (2026-12-12) |
| I-6 | ms-notifications: fijar `google-auth>=2.63` en `requirements.txt` (hoy sin versión). `confidencial/token.pickle` se creó con una versión nueva y con `google-auth` 2.48 no se puede leer: todos los envíos responden 500 | Correos de 2FA, bienvenida y recuperación (ADR-007) | — | — | Pendiente |
| I-7 | Índice único sobre `user.email`: `db.user.createIndex({email: 1}, {unique: true, name: 'email_unico'})`. Antes, comprobar que no haya correos con mayúsculas ni repetidos (en `db_security` y `ms-security-refactor` no los hay al 2026-12-13). Pasa al script de inicialización de la fase 6 | Última barrera de B-6 ante dos peticiones a la vez ([ADR-018](../adr/ADR-018-correo-unico-y-normalizado.md)) | `fix/b6-correo-unico`: traduce el duplicado a 409 | Antes de pasar a `main` | Hecho en `ms-security-refactor` (2026-12-13); falta el script de la fase 6 y `db_security` si se conserva; desde `feat/f6-script-inicializacion` lo crea `docker/init/mongo-init.js` |
| I-8 | Índice único parcial sobre el usuario del perfil: `db.profile.createIndex({'user.$id': 1}, {unique: true, name: 'perfil_por_usuario', partialFilterExpression: {'user.$id': {$exists: true}}})`. Antes, comprobar que ningún usuario tenga dos perfiles (en `db_security` y `ms-security-refactor` no los hay al 2026-12-13). Pasa al script de inicialización de la fase 6 | Última barrera de B-8 ante dos peticiones a la vez ([ADR-020](../adr/ADR-020-un-perfil-por-usuario.md)) | `fix/b8-perfil-unico`: traduce el duplicado a 409 | Antes de pasar a `main` | Hecho en `ms-security-refactor` (2026-12-13); falta el script de la fase 6 y `db_security` si se conserva; desde `feat/f6-script-inicializacion` lo crea `docker/init/mongo-init.js` |
| I-9 | Borrar las sesiones huérfanas (de usuarios que ya no existen): con mongosh, las `session` cuyo `user.$id` no está en `user`. En `db_security` hay 17 (2 activas) al 2026-12-13. Pasa al script de inicialización de la fase 6 | Datos que dejó B-11 antes del arreglo: tokens y códigos 2FA de usuarios borrados ([ADR-022](../adr/ADR-022-borrar-un-usuario-con-todo-lo-suyo.md)) | `fix/b11-borrar-usuario`: ya no se crean | Antes de pasar a `main` | Hecho en `ms-security-refactor` (2026-12-13: 18 borradas); falta el script de la fase 6 y `db_security` si se conserva; desde `feat/f6-script-inicializacion`: `docker/init/limpieza.js` |
| I-10 | Correr `docker/init/mongo-init.js` sobre la base que use ms-security antes de desplegar este refactor (primero con `DRY_RUN=1`), y `grant-admin.js` si la base es nueva. Si se conserva `db_security`, también `limpieza.js`. Ver `docker/init/README.md` | Los permisos pasan a `{id}` (ADR-013), los roles a minúsculas (ADR-010) y se crean los índices; el código nuevo no reconoce `?` | `feat/f6-script-inicializacion`: hecho en `ms-security-refactor` y probado en una base temporal vacía, ya borrada | Antes de desplegar | Pendiente |
| I-11 | En cada copia de `src/main/resources/application.properties` (no está versionado y Docker lo empaqueta): `default.role.patient=patient` y `default.role.doctor=doctor`, o quitar esas dos líneas (son el valor por defecto). Con los ObjectId viejos el servicio no arranca: "Faltan roles del sistema: 6a0b…" | ADR-010 §5: los roles por defecto se buscan por nombre | `feat/f6-roles-del-sistema` | Antes de desplegar | Pendiente |
| I-12 | `nginx.conf`: límite de intentos por IP en las rutas públicas de autenticación de ms-security, con la configuración de la sección [I-12](#i-12-límite-de-intentos-en-nginx). Probarlo con Docker: el intento 16 seguido dentro de un minuto responde `429`, y `authorize` nunca. Ajustar los valores si hace falta | ADR-015, S-12: sin límite, el login, el 2FA, el registro y recuperar contraseña admiten fuerza bruta. ms-security no lleva dependencias nuevas | `fix/f7-secreto-y-limites`: sin cambios en ms-security | Antes de desplegar | Pendiente |
| I-13 | `MS_SECRET_KEY` con valor en el `.env` de Docker y en cada `application.properties` local (`ms.secret.key`), el mismo que usa ms-clasificator. Sin él, ms-security no arranca | ADR-015, S-10 | `fix/f7-secreto-y-limites` | Antes de desplegar | Pendiente |
