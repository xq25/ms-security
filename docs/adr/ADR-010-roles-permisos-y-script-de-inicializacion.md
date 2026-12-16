# ADR-010: Roles, permisos mínimos y script de inicialización

- **Estado:** Aceptado
- **Fecha:** 2026-12-08
- **Área:** Seguridad / Persistencia
- **Cierra:** D-1, D-2, D-3 y D-7 del [plan](../refactor/PLAN-REFACTOR.md)

## Contexto
- Los permisos viven solo en Atlas, sin fuente versionada: no se puede levantar una base nueva ni revisar quién puede qué.
- Los nombres de rol no siguen un estándar (`Patient`, `Doctor`, `admin`, `Security Admin`).
- `Role.name` no es único y cualquier rol se puede renombrar o borrar desde la API. Es un riesgo hoy: ms-clasificator decide quién es administrador por el nombre exacto `admin`.
- Los roles por defecto se configuran por ObjectId (`default.role.patient = 6a0b…`), que cambia en cada base.

## Decisión

### 1. Modelo
- **ms-security decide la acción** (rol + método + ruta). **El servicio dueño del dato decide sobre qué datos** (`OwnershipPolicy` en ms-security, [ADR-008](ADR-008-pertenencia-de-usuarios-y-perfiles.md); `AccessPolicy` en ms-clasificator, ms-clasificator ADR-014).
- Negar por defecto: sin permiso explícito no hay acceso.
- `/api/public/**` y `getway/security/api/**` no pasan por permisos.

### 2. Nombres de rol: siempre en minúsculas
- Todos los nombres de rol van en **minúsculas**, sin espacios; las palabras se separan con guion.
- La API guarda el nombre normalizado (recortado y en minúsculas); las comparaciones son exactas sobre ese nombre.
- Cambios en Atlas, que aplica el script: `Patient` → `patient`, `Doctor` → `doctor`, `Security Admin` → `security-admin`. `admin` no cambia (ms-clasificator lo compara exacto; plan, 7.1, condición 2). Las asignaciones (`userRole`) apuntan al id del rol, así que no se pierden.

### 3. Roles (D-1, D-2, D-3)

| Rol | Para qué | No puede |
|---|---|---|
| `patient` | Ver sus visitas, diagnósticos e imágenes; gestionar su usuario, perfil y foto | Escribir datos clínicos; ver clasificaciones; ver otros usuarios |
| `doctor` | Atender: pacientes, historias, datos clínicos, diagnósticos, subir imágenes; clasificar su cola; **leer** los catálogos (listados incluidos) | Modificar catálogos; borrar pacientes o historias clínicas; administrar doctores o seguridad |
| `admin` | **Todo el sistema**: ms-clasificator y ms-security | — |
| `security-admin` | Solo ms-security: usuarios, roles, permisos, asignaciones, sesiones | Rutas de ms-clasificator |
| `catalog-admin` | Solo crear, editar y borrar los catálogos de ms-clasificator: `medical-diagnostics`, `primitive-datums`, `medical-image-types`, `evaluation-areas`, `datasets`, `dataset-categories`, `diagnostic-category-datasets` | Datos clínicos, doctores y seguridad |

- **D-1:** `admin` recibe todas las rutas de `security-admin` además de las de ms-clasificator.
- **D-2:** solo `admin` borra pacientes e historias clínicas.
- **D-3:** el doctor ve los listados de los catálogos y no los modifica; los modifican `admin` y el rol de catálogos.
- El rol de catálogos se llama **`catalog-admin`** (2026-12-12). Recibe las lecturas y escrituras de los siete catálogos; sin las lecturas no podría abrir las pantallas que administra.
- La matriz de rutas por rol es la de la sección 5.3 del plan con estos ajustes. Su fuente única es el script (punto 6).

### 4. Roles del sistema protegidos (D-7)
`patient`, `doctor`, `admin`, `security-admin` y el rol de catálogos son **roles del sistema**:
- **Índice único** sobre `role.name`.
- No se pueden renombrar ni borrar desde la API (`409`).
- El servicio **no arranca** si falta alguno.

### 5. Roles por defecto por nombre (D-7)
- `default.role.patient = patient` y `default.role.doctor = doctor` (antes ObjectIds); son también el valor por defecto en el código, así que la propiedad puede faltar. Se buscan por nombre en cada uso (`DefaultRoles`).
- Al arrancar, `DefaultRoles` comprueba los cinco roles del sistema y los dos por defecto; si falta alguno, el servicio no arranca y dice cuál falta y que se corra `docker/init/mongo-init.js`.
- `assign-role/{doctor|patient}` de ms-clasificator ya usa la clave, así que no cambia.
- El registro público asigna siempre `patient`; el cliente no elige rol ([ADR-014](ADR-014-autenticacion-y-sesiones.md)).

### 6. Script de inicialización
Implementado en `docker/init/` (ver su README): `permisos.json` (los datos), `mongo-init.js` (los aplica), `grant-admin.js` (primer `admin`, sobre un usuario ya registrado) y `limpieza.js` (I-9, aparte).

**Decisiones al conciliar Atlas con la matriz (2026-12-13):**
- Cinco permisos de rutas que no existen (`/api/users/search/by-email`, `by-name`, `/api/roles/search/by-name`, `/api/permissions/search/by-url`, `by-model`) van en `retirados`: el script borra solo esos, con sus asignaciones.
- Rutas reales sin permiso: se agregan según la matriz, incluidos los `count` que usa el panel. `GET /api/medical-images/{id}/url` solo para `admin` (nadie la usa en el front).
- `/api/sessions/**`: permisos **sin roles** hasta corregir S-9 (devuelven token y código 2FA). Con S-9 corregido (fase 7) siguen sin roles: ninguna pantalla las usa; `POST` y `PUT` pasaron a `retirados`.
- En `sinPermiso`, con su motivo: `GET /api/users/email/{correo}` (un correo nunca llena `{id}` y el front no la usa) y `POST`/`DELETE /api/users/{id}/session/{id}` (uso interno del login).
- `doctor` deja de escribir catálogos y de ver la cola, los datos y las áreas de **otro** doctor; conserva `doctors/user-id`, `doctor-areas/doctor/{id}` y su cola `me`, que es lo que usa el front.
- `patient` y `doctor` dejan `GET` y `DELETE /api/profiles/{id}`; el front usa `profiles/user/{id}`.
- Cada permiso del archivo queda **exactamente** con los roles del sistema que lista; las asignaciones a otros roles no se tocan.
- Índices: los de I-7 e I-8 y los únicos de `role.name`, `permission {url, method}`, `rolePermission` y `userRole`; un repetido responde 409.

- **Ubicación:** `docker/init/mongo-init.js`, ejecutado por la imagen de Mongo (`docker-entrypoint-initdb.d`) o a mano con `mongosh <uri> docker/init/mongo-init.js`.
- **Idempotente:** `updateOne(..., {upsert: true})` por clave natural: rol por `name`, permiso por `{url, method}`, `rolePermission` por `{role, permission}`. No borra lo que no está en el script; reporta la diferencia.
- **Fuente única de la matriz:** lista de permisos y, por rol, los permisos que recibe. Un cambio de permisos es un cambio en el script con su PR.
- **Sin usuarios ni contraseñas.** El primer `admin` se crea con un procedimiento documentado aparte (variable de entorno de un solo uso o comando manual). *Modificado por [ADR-026](ADR-026-usuarios-fijos.md): el script crea seis usuarios fijos (dos admin, dos doctor, dos patient), con la contraseña como hash.*
- **Antes de escribirlo** se exportan los permisos actuales de Atlas y se comparan con la matriz; las diferencias se deciden una por una con el responsable.
- **Prueba:** cada permiso del script corresponde a una ruta que existe en algún controlador; `patient` no tiene rutas de escritura de ms-clasificator; `admin` existe con ese nombre exacto.

## Alternativas consideradas
- **`admin` solo para ms-clasificator.** Era la recomendación del plan; el responsable decidió que `admin` administre todo.
- **Conservar los ObjectIds en la configuración.** Se descarta: cambian en cada base y una base nueva no funciona sin editar la configuración.
- **Nombres sin normalizar y comparación sin distinguir mayúsculas.** Se descarta: un estándar único evita ambigüedades y duplicados.

## Consecuencias
- `admin` es el rol más poderoso (puede asignar roles, incluido `admin`); debe tenerlo muy poca gente.
- Una base nueva se levanta solo con el script.
- Renombrar los roles en Atlas es una migración de datos coordinada con el despliegue; ms-clasificator no cambia.
- Para probar un rol hay que usar un usuario que solo tenga ese rol (hoy varios usuarios tienen `patient` y `doctor`).
