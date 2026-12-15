# Pruebas: autorización y pertenencia (Z-2 a Z-6, Z-10, A-6, A-7)

- **Fecha:** 2026-12-12
- **Rama:** `test/pruebas-autorizacion`
- **Entorno:** el mismo de [persistencia-errores](persistencia-errores.md): ms-security en local contra `ms-security-refactor` ([ADR-017](../../adr/ADR-017-base-de-datos-del-refactor.md)), ms-notifications y ms-clasificator apagados.
- **Usuarios de prueba** (registrados por `POST /api/public/security/register`; cada uno quedó con `Patient` y un perfil vacío; después, en la base de prueba, se les cambió el rol para que tengan **uno solo**):

| Usuario | Rol |
|---|---|
| `prueba-paciente@example.com`, `prueba-paciente2@example.com` ("el otro") | `Patient` |
| `prueba-doctor@example.com` | `Doctor` |
| `prueba-soloadmin@example.com` | `admin` |
| `prueba-secadmin@example.com` | `Security Admin` |
| `prueba-victima@example.com` | `Patient`; para las pruebas que borran |

## Cambios de datos en la base de prueba

Hechos con la API como administrador (`POST /api/permissions`, `POST /api/role-permission/role/{r}/permission/{p}`), solo en `ms-security-refactor`:
- **I-3:** permiso nuevo `PUT /api/users/?/password` (modelo `User`) para `Patient`, `Doctor`, `admin` y `Security Admin`.
- **Matriz 5.3:** `GET /api/users/?` y `PUT /api/users/?` para `Patient` y `Doctor` (antes no los tenían). La pertenencia ya está desplegada en el código, como pide la nota de la matriz.

## Z-2: interceptor — OK

| Petición | Resultado |
|---|---|
| `GET /api/profiles/user/{propio}` sin token | 401 "Token inválido o sesión expirada." |
| Mismo, con el token del paciente vencido (mismos claims y firma válida con la clave local, `exp` en el pasado) | 401, mismo mensaje |
| Mismo, con un token mal formado | 401, mismo mensaje |
| Mismo, con el token vigente | 200 |
| Paciente `GET /api/users` (su rol no tiene la ruta) | 403 "No tienes permiso para realizar esta acción." |
| `authorize` con el token vencido | 200 `{allowed: false, userId: null, roles: []}` |

El token es HS512 y lleva `email`, `name`, `id`, `sid`, `sub`, `iat` y `exp`.

## Z-3: pertenencia de usuarios — OK

Con los permisos copiados de Atlas, paciente y doctor reciben 403 en todas las rutas de `/api/users`: sus roles no las tienen. Con las rutas de la matriz asignadas:

| Petición (paciente y doctor, igual) | Resultado |
|---|---|
| `GET /api/users/{propio}` | 200, solo `id`, `name`, `email` |
| `GET /api/users/{otro}` | 404 "Usuario no encontrado" |
| `PUT /api/users/{propio}` | 200 |
| `PUT /api/users/{otro}` | 404; el otro no cambia |
| `GET /api/users/email/{correo de otro}`, `GET /api/users` | 403 (sus roles no tienen la ruta) |
| `PUT /api/users/{propio}` con el **correo de otro** | **200** (B-6): revertido en el acto |

## Z-4: pertenencia de perfiles — OK, con un bug (B-8)

| Petición (paciente y doctor, igual) | Resultado |
|---|---|
| `GET /api/profiles/user/{propio}`, `PUT /api/profiles/{propio}` | 200 |
| `GET /api/profiles/user/{otro}`, `GET`, `PUT` y `DELETE /api/profiles/{perfil de otro}` | 404; el perfil del otro no cambia |
| `POST /api/profiles` con el `user` de otro en el cuerpo | 201, a nombre de quien pide ✓, pero **es un segundo perfil** (B-8) |
| Después, `GET /api/profiles/user/{propio}` | **500** (dos perfiles para el mismo usuario). Se borró el duplicado de la base de prueba |

## Z-5: pertenencia de fotos (API) — OK

| Petición (paciente y doctor, igual) | Resultado |
|---|---|
| El otro sube una foto y la pone en su perfil; `DELETE /api/photos/delete?url={esa foto}` | 404 "Foto no encontrada"; el archivo sigue en `uploads/photos` |
| Sube la propia, la pone en su perfil y la borra | 200 "Foto eliminada correctamente"; el archivo se borra |

Después de borrar una foto, el perfil sigue apuntando a su URL (B-9). Falta la parte del front (`resetPhoto`): `test/pruebas-front`.

## Z-6: administradores — OK

`admin` y `Security Admin`, cada uno como único rol:

| Petición | Resultado |
|---|---|
| `GET` y `PUT /api/users/{otro}`, `GET /api/users` | 200 |
| `GET /api/profiles/user/{otro}`, `GET` y `PUT /api/profiles/{perfil de otro}` | 200 |
| `DELETE /api/photos/delete?url={foto de otro}` | 200; el archivo se borra |
| `admin`: `DELETE /api/profiles/{perfil de víctima}` | 200; la víctima ya no tiene perfil |
| `GET /api/users/email/{otro}` | 403: ningún rol tiene ese permiso en Atlas (se concilia en la fase 6) |

## Z-10: ruta nueva de contraseña — OK

| Petición | Resultado |
|---|---|
| Paciente `PUT /api/users/{propio}/password` | 200 "Contraseña actualizada correctamente"; el hash queda `pbkdf2-sha256$600000$…` |
| Paciente, la de otro | 404 "Usuario no encontrado" |
| Vacía o sin el campo | 400 "La contraseña es obligatoria" |
| `Security Admin`, la de otro | 200 |

Entrar con la contraseña nueva pasa por el login con captcha: queda para `test/pruebas-auth`.

## A-6 y A-7: cerrar sesión y token emitido — OK (A-7 parcial)

| Paso | Resultado |
|---|---|
| Token del registro en una ruta protegida y en `authorize` | 200; `authorize` devuelve el `userId` y `["Patient"]` |
| `PUT /api/public/security/logout` con el id de la sesión | 200 "Sesión cerrada correctamente" |
| El mismo token en una ruta protegida | 401 |
| El mismo token en `authorize` | 200 `{allowed: false, userId: null, roles: []}` (ms-clasificator responde 401) |
| Logout repetido | 200 |

A-7 está probada con el token del registro; con el del login y OAuth queda para `test/pruebas-auth`.

## Registro (L-1)

Log de esta sesión (622 líneas, `DEBUG`): sin tokens, cabeceras `Authorization`, hashes ni contraseñas. El correo aparece completo en el `DEBUG` del interceptor, que escribe la URL: `GET /api/users/email/{correo}`. Las dos trazas de error son los 500 de B-8.
