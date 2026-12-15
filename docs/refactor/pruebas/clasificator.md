# Pruebas: ms-clasificator (C-1, C-2, A-19, L-1)

- **Fecha:** 2026-12-12
- **Rama:** `test/pruebas-clasificator`
- **Entorno:** Docker Compose. El contenedor `ms-security` se reconstruyó con el código del refactor y apunta a `ms-security-refactor` (I-5) con `JWT_SECRET` propio (I-4); ms-clasificator, nginx, minio, mysql y ms-notifications son los de siempre. Las peticiones pasan por nginx (`localhost/api/security/…`, `localhost/api/clasificator/…`); `MS_SECRET_KEY` se leyó del `.env`, sin mostrarla.

## C-1: rutas `getway`

| Petición | Resultado |
|---|---|
| `GET getway/security/api/{id}/exist` con `secretKey` | 200 `data: true` |
| Lo mismo sin `secretKey` / con una incorrecta | 401 "Invalid secret key" |
| `{id}/exist` de un id que no existe | 200 `data: false` |
| `get-name/{id}`, `get-email/{id}` | 200 con el nombre / el correo |
| `user/email/{correo}` | 200 `{id, name, email}`, sin contraseña |
| `user-exist/email/{correo}` | 200 `data: true` |
| `{id}/assign-role/admin` | 400 "Rol no permitido" |

Flujo real desde ms-clasificator, con un token `admin`:

- `POST /api/doctors` con un usuario `Patient`: 200 "Doctor creado exitosamente. Rol 'doctor' asignado correctamente al usuario."; en ms-security el usuario queda con `Patient` y `Doctor` (`exist` + `assign-role/doctor`).
- `GET /api/doctors/{id}`: 200 con `userInfo` `{name, email}` (`get-name` + `get-email`).
- `POST /api/doctors` con un `userId` que no existe: 400 "No existe un usuario con el userId…".

**OK.**

## C-2: borrar un usuario con relación clínica

- Con el doctor creado: `DELETE /api/users/{id}` → 409 "No se puede eliminar el usuario porque tiene un Doctor o Paciente asociado en el sistema".
- Después de borrar el doctor en ms-clasificator: 200 "Usuario eliminado correctamente"; `GET` → 404; en la base no quedan el usuario, su perfil ni sus roles.
- Quedan sus sesiones (1, ya cerrada): ver B-11.

**OK.**

## A-19: el logout revoca también en ms-clasificator

Usuario nuevo registrado por nginx. Con su token, `GET /api/patients/user-id/{id}` en ms-clasificator pasa la autorización (400 de negocio: aún no es paciente). Después de `logout`, la misma petición con el mismo token → **401 "Token inválido o usuario no encontrado"**. **OK.**

## L-1: log del contenedor

En `docker logs ms-security` después de C-1, C-2 y A-19 no aparecen tokens, la cabecera `Authorization`, `secretKey`, códigos 2FA ni hashes; el único correo va enmascarado (`p***@example.com`). La única línea con "password" es la del driver de Mongo, que lo muestra como `<hidden>`. **OK.**
