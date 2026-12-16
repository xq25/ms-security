# ms-security

Microservicio de seguridad del sistema de clasificación de imágenes médicas. Se encarga de:

- usuarios, perfiles y fotos de perfil;
- autenticación: login con contraseña, reCAPTCHA y segundo factor por correo; login con Google, GitHub y Microsoft (Firebase); recuperación de contraseña;
- sesiones con JWT;
- roles, permisos y la autorización de cada petición, también la de ms-clasificator.

Spring Boot 4, Java 21 y MongoDB (Atlas).

## Arquitectura

Hexagonal, organizada por feature ([ADR-001](docs/adr/ADR-001-arquitectura-hexagonal-por-feature.md)). Cada feature tiene `domain`, `application` (casos de uso y puertos) e `infrastructure` o `api` (adaptadores):

| Paquete | Contenido |
|---|---|
| `auth` | Registro, login, 2FA, OAuth, recuperación de contraseña, sesiones y JWT |
| `access` | Roles, permisos, asignaciones y la decisión de autorización (`authorize`, `permissions-validation`) |
| `user` | Usuarios, perfiles, fotos y pertenencia (un usuario solo ve y cambia lo suyo; el administrador, todo) |
| `integration` | Rutas internas para ms-clasificator y clientes de ms-clasificator y ms-notifications |
| `shared` | `ApiResponse`, excepciones y su manejo global |
| `platform` | Configuración de Spring: interceptor de seguridad, CORS, Firebase |

Todas las respuestas usan `ApiResponse` (`{success, message, data, timestamp}`). Errores: 400 datos inválidos, 401 sin sesión válida, 403 sin permiso, 404 no existe o no es tuyo, 409 conflicto, 503 servicio vecino caído, 500 inesperado (mensaje genérico).

## Configuración

Las variables de todo el sistema están en el documento central del repositorio raíz: [../docs/VARIABLES-DE-ENTORNO.md](../docs/VARIABLES-DE-ENTORNO.md).

ms-security necesita dos archivos en `src/main/resources/` que **no se versionan**:

| Archivo | Qué es |
|---|---|
| `application.properties` | Copia de [`application.properties.example`](src/main/resources/application.properties.example) con los valores reales |
| `serviceAccountKey.json` | Cuenta de servicio de Firebase (ver [Servicios externos](#servicios-externos)). Se empaqueta en el JAR |

| Propiedad | Variable en Docker | Para qué |
|---|---|---|
| `spring.mongodb.uri` | `MONGO_URI` | Conexión a MongoDB |
| `spring.mongodb.database` | `MONGO_DATABASE` | Base de datos (`ms-security-refactor`) |
| `jwt.secret` | `JWT_SECRET` | Firma de los JWT; 64 caracteres o más, obligatoria |
| `ms.secret.key` | `MS_SECRET_KEY` | Cabecera `secretKey` entre ms-security y ms-clasificator; la misma en los dos |
| `captcha.key` | — | Clave secreta de reCAPTCHA v3 (ver [Servicios externos](#servicios-externos)) |
| `app.front.url` | `FRONT_URL` | URL del front, para el enlace del correo de recuperación |
| `notifications.url`, `clasificator.url` | — (perfil `docker`) | URLs de los servicios vecinos |
| `jwt.expiration`, `rest.expiration` | — | Vigencia del token (1 h) y del enlace de recuperación (5 min) |

El perfil `docker` ([application-docker.properties](src/main/resources/application-docker.properties)) cambia las URLs a los nombres de servicio del compose.

## Servicios externos

Se configuran una vez por despliegue, en sus consolas. Las claves públicas van en el `environment` del front y las secretas aquí.

**reCAPTCHA v3** ([consola de reCAPTCHA](https://www.google.com/recaptcha/admin)):
1. Crear un sitio de tipo **reCAPTCHA v3** (basado en puntuación). Una clave v2 no sirve: el servidor exige un `score` de 0,5 o más.
2. Agregar los dominios del front (`localhost` para pruebas y el dominio público).
3. La *clave del sitio* va en el front (`captchatkey`); la *clave secreta*, en `captcha.key`.

**Firebase** ([consola de Firebase](https://console.firebase.google.com)), un solo proyecto para el front y ms-security:
1. *Authentication → Sign-in method*: habilitar **Google**, **GitHub** y **Microsoft**.
   - GitHub: crear una OAuth App en GitHub (*Settings → Developer settings → OAuth Apps*) con la *callback URL* que muestra Firebase, y copiar su Client ID y secreto en Firebase.
   - Microsoft: registrar una aplicación en Microsoft Entra ID (Azure) con esa misma *callback URL*, y copiar su Application ID y secreto en Firebase.
2. *Authentication → Settings → Authorized domains*: agregar el dominio del front.
3. *Configuración del proyecto → Tus apps*: registrar una app web; su configuración va en el `environment` del front (`firebase`).
4. *Configuración del proyecto → Cuentas de servicio → Generar nueva clave privada*: el archivo descargado es `src/main/resources/serviceAccountKey.json`.

**MongoDB Atlas**: la URI sale de *Database → Connect → Drivers*. La IP desde la que corre ms-security tiene que estar permitida en *Network Access*. Después de crear la base, correr el script del [primer arranque](#primer-arranque-la-base-de-datos).

**Correos**: los envía ms-notifications con una cuenta de Gmail; sus credenciales se explican en su README.

## Primer arranque: la base de datos

El script [docker/init/mongo-init.js](docker/init/mongo-init.js) deja una base lista: los cinco roles del sistema (`admin`, `security-admin`, `catalog-admin`, `doctor`, `patient`), los permisos de [permisos.json](docker/init/permisos.json), los índices y seis usuarios fijos ([ADR-026](docs/adr/ADR-026-usuarios-fijos.md)):

| Rol | Nombre | Correo |
|---|---|---|
| `admin` | Felipe Buitrago Carmona | `felipe.buitrago@ucaldas.edu.co` |
| `admin` | Jacobo Quintero Ramirez | `jacobo.quintero54102@ucaldas.edu.co` |
| `doctor` | Felipe Buitrago Carmona | `felipebuitragocarmona@gmail.com` |
| `doctor` | Jacobo Quintero Ramirez | `jacoboq92@gmail.com` |
| `patient` | Felipe Buitrago Carmona | `felipebuitragocarmona+paciente@gmail.com` |
| `patient` | Jacobo Quintero Ramirez | `jacoboq92+paciente@gmail.com` |

Sus contraseñas iniciales se entregan aparte (el script solo guarda el hash). Conviene cambiarlas después del primer ingreso. Administradores y médicos también pueden entrar con Google, porque el login OAuth busca el usuario por correo; las cuentas `+paciente` entran solo con contraseña.

Cada usuario tiene un `_id` fijo: el script `docker/init/03-usuarios-demo.sql` de ms-clasificator crea con esos mismos valores los dos médicos y los dos pacientes, con historias clínicas de ejemplo. Por eso hay que correr los dos scripts sobre bases nuevas.

```bash
MS_SECURITY_DB=ms-security-refactor mongosh "<uri>" --file docker/init/mongo-init.js
```

Es idempotente: se puede correr de nuevo sin duplicar nada y sin tocar una contraseña ya cambiada. Más detalle en [docker/init/README.md](docker/init/README.md).

## Cómo correrlo

**En local** (puerto 8080), con `application.properties` y `serviceAccountKey.json` listos:

```bash
./mvnw spring-boot:run
```

Para enviar correos hace falta ms-notifications en `notifications.url`, y para registrar pacientes, ms-clasificator en `clasificator.url`.

**En Docker**, desde el repositorio raíz, con el `.env` listo:

```bash
docker compose up -d --build ms-security
```

nginx lo publica en `http://localhost/api/security/`. Las fotos se guardan en el volumen `ms_security_photos`.

## Autenticación

| Paso | Ruta |
|---|---|
| Registro de paciente (crea el usuario aquí y el paciente en ms-clasificator) | `POST /api/public/security/register` |
| Login con contraseña y reCAPTCHA; envía un código por correo | `POST /api/public/security/login` |
| Segundo factor: devuelve el JWT | `PUT /api/public/security/validateCode2FA` |
| Login con Google, GitHub o Microsoft (token de Firebase); `202` si el correo no está registrado ([ADR-027](docs/adr/ADR-027-registro-por-oauth.md)) | `POST /api/public/security/login/oauth/{google,github,microsoft}` |
| Completar el registro de paciente tras ese `202` (crea el usuario sin contraseña y el paciente en ms-clasificator) | `POST /api/public/security/register/oauth/{google,github,microsoft}` |
| Pedir el enlace de recuperación (siempre responde lo mismo) | `POST /api/public/security/reset-password` |
| Abrir el enlace: sesión limitada para cambiar la contraseña | `POST /api/public/security/get-temporal-session` |
| Cambiar la contraseña | `PUT /api/users/{id}/password` |
| Cerrar sesión con el propio token | `PUT /api/public/security/logout` |

Las demás rutas piden `Authorization: Bearer <token>`. El interceptor comprueba la sesión y el permiso del rol para el método y la ruta ([ADR-013](docs/adr/ADR-013-coincidencia-de-permisos-por-patron.md)).

Reglas de seguridad principales:
- la contraseña se guarda con PBKDF2 y nunca sale en una respuesta ([ADR-009](docs/adr/ADR-009-la-contrasena-nunca-sale.md), [ADR-012](docs/adr/ADR-012-hash-de-contrasenas.md));
- solo sirve el último enlace de recuperación, una vez; cambiar la contraseña cierra las demás sesiones del usuario ([ADR-025](docs/adr/ADR-025-un-solo-enlace-de-recuperacion.md));
- nginx limita los intentos en las rutas públicas de autenticación ([ADR-015](docs/adr/ADR-015-endurecimiento.md)).

## Rutas

| Base | Qué gestiona |
|---|---|
| `/api/public/security` | Autenticación y autorización (`authorize`, `permissions-validation`) |
| `/api/users` | Usuarios, cambio de contraseña, asignación de perfil y sesión |
| `/api/profiles`, `/api/photos` | Perfiles y fotos de perfil |
| `/api/roles`, `/api/permissions` | Roles y permisos |
| `/api/role-permission`, `/api/user-role` | Asignaciones |
| `/api/sessions` | Consultar y cerrar sesiones |
| `/api/security-stats` | Resumen para el Panel: usuarios, usuarios con sesión abierta, sesiones abiertas, roles, permisos y usuarios sin rol (con los primeros 6, para asignarles uno) |
| `/getway/security/api` | Rutas internas para ms-clasificator, con la cabecera `secretKey`; nginx no las publica |

Colección de Postman: [docs/api/ms-security.postman_collection.json](docs/api/ms-security.postman_collection.json), con el environment de ejemplo [docs/api/ms-security.postman_environment.json](docs/api/ms-security.postman_environment.json).

## Pruebas

```bash
./mvnw test -Dtest='!MsSecurityApplicationTests'
```

`MsSecurityApplicationTests` levanta el contexto completo y necesita la base y Firebase, por eso se excluye. La evidencia de las pruebas manuales del refactor está en [docs/refactor/pruebas/](docs/refactor/pruebas/).

## Documentación

- Decisiones de arquitectura: [docs/adr/](docs/adr/README.md).
- Plan y evidencia del refactor: [docs/refactor/](docs/refactor/PLAN-REFACTOR.md).
- Bugs conocidos: [docs/bugs-conocidos.md](docs/bugs-conocidos.md).
