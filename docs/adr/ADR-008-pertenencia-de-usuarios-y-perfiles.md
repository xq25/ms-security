# ADR-008: Pertenencia de usuarios y perfiles (dueño o administrador)

- **Estado:** Aceptado
- **Fecha:** 2026-12-08
- **Área:** Seguridad
- **Equivale a:** ms-clasificator ADR-014
- **Cierra:** D-6 y los hallazgos P-1, P-3 y P-6 del [plan](../refactor/PLAN-REFACTOR.md)

## Contexto
El `SecurityInterceptor` valida solo rol + método + ruta. Ningún servicio compara el id de la ruta con el usuario del token:
- `GET/PUT /api/users/{id}` leen y modifican cualquier usuario (P-1).
- `/api/profiles/**` lee, edita o borra cualquier perfil, y `POST /api/profiles` acepta un `user` arbitrario en el cuerpo (P-3).
- `DELETE /api/photos/delete?url=...` borra cualquier foto (P-6).

## Decisión
1. **`OwnershipPolicy`** en `access/application`. Deja pasar al **dueño** (usuario del token) y a los roles **`admin`** y **`security-admin`** ([ADR-010](ADR-010-roles-permisos-y-script-de-inicializacion.md)).
2. Se aplica **en los servicios**, no en los controladores:

   | Operación | Regla |
   |---|---|
   | `GET`, `PUT /api/users/{id}`, `PUT /api/users/{id}/password` | Dueño o administrador |
   | `GET /api/users` | Solo administradores |
   | `GET`, `PUT`, `DELETE /api/profiles/{id}`, `GET /api/profiles/user/{userId}` | Dueño o administrador |
   | `GET /api/profiles` | Solo administradores |
   | `POST /api/profiles` | Un no administrador solo crea su propio perfil: el `userId` sale del token, no del cuerpo |
   | `DELETE /api/photos/delete` | Solo la foto del perfil propio, o administrador |

3. **Recurso ajeno = no encontrado (D-6).** Se responde **`404`** con el mismo mensaje que un id inexistente (`"Usuario no encontrado"`, `"Perfil no encontrado"`). Así no se pueden recorrer ids para saber qué existe.
4. Las dos capas se aplican siempre (Defense in Depth, [ADR-011](ADR-011-defense-in-depth.md)): un permiso de ruta mal asignado no basta para tocar datos ajenos, y un error en la pertenencia no abre rutas que el rol no tiene.

## Implementación (`fix/fase-4-pertenencia`, 2026-12-11)
- **Quién pide:** el `SecurityInterceptor` deja en la petición un `Actor` (id y nombres de rol) cuando concede el permiso; los servicios lo leen con el puerto `CurrentActor` ([ADR-007](ADR-007-puertos-hacia-servicios-externos.md), punto 3). Sin `Actor` (fuera de una petición protegida) no pasa nadie.
- **Administradores:** los nombres se comparan sin mayúsculas y con los espacios convertidos en guiones, así que pasan `admin`, `Security Admin` (nombre actual en Atlas) y `security-admin` (nombre tras el script de la fase 6).
- **Mensajes del 404:** `"Usuario no encontrado"`, `"Perfil no encontrado"`, `"Perfil no encontrado para ese usuario"` (los mismos de un id inexistente) y `"Foto no encontrada"`. Los listados (`GET /api/users`, `GET /api/profiles`) responden 404 a un no administrador.
- **`GET /api/users/email/{email}`** sigue la misma regla que `GET /api/users/{id}`: dueño o administrador.
- **Fotos:** "la foto propia" es la que está en el perfil del usuario que pide. Un perfil sin usuario (DBRef roto) solo lo ve un administrador.
- **Pendiente (P-7):** `PUT /api/profiles/{id}` acepta cualquier URL en `photo`, así que alguien puede apuntar su perfil a la foto de otro y borrarla. Cerrarlo exige registrar quién sube cada foto; se deja para la fase 7. **Corregido** en [ADR-021](ADR-021-dueno-de-las-fotos.md): el dueño va en el nombre del archivo.

## Alternativas consideradas
- **`403` para recursos ajenos.** Se descarta: confirma que el recurso existe.
- **Comprobar en el controlador.** Se descarta: la regla se repetiría y quedaría fuera de las pruebas de los servicios.

## Consecuencias
- Las rutas `GET/PUT /api/users/?` y `PUT /api/users/?/password` **no se asignan a `patient`** hasta que esta regla esté desplegada.
- El rol de administración de catálogos ([ADR-010](ADR-010-roles-permisos-y-script-de-inicializacion.md)) no es administrador para esta regla.
- Pruebas obligatorias: un usuario no lee ni modifica el usuario, el perfil ni la foto de otro; un administrador sí.
