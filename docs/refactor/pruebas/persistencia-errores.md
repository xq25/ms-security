# Pruebas: persistencia, errores y registro (P-1, E-1, L-1)

- **Fecha:** 2026-12-12
- **Rama:** `test/pruebas-persistencia-errores` (código de `feat/re-estructuracion` después del PR #35)
- **Entorno:** ms-security en local (`mvnw spring-boot:run`, log en `DEBUG` para `backend.ms_security`) contra la base `ms-security-refactor` de Atlas, copia de `db_security` con los mismos ids ([ADR-017](../../adr/ADR-017-base-de-datos-del-refactor.md)). ms-notifications y ms-clasificator apagados. `JWT_SECRET` aleatorio de 88 caracteres por variable de entorno.
- **Usuario de prueba:** `prueba-admin@example.com`, registrado por `POST /api/public/security/register` (no sale correo: ms-notifications apagado) y con `admin` y `Security Admin` asignados en la base de prueba. Contraseña y token fuera del repositorio.

Antes de arrancar hubo que limpiar `target/` (`mvnw clean`): quedaban clases compiladas de los paquetes anteriores al refactor (`backend.ms_security.Controllers.PermissionController`) y Spring no arrancaba por nombres de bean repetidos. Solo afecta a una compilación local vieja; la imagen de Docker compila desde cero.

## P-1: los datos existentes se siguen leyendo — OK

| Consulta | Resultado |
|---|---|
| `GET /api/users`, `/roles`, `/permissions`, `/profiles` | 200; 15, 4, 151 y 11 registros (los de la copia más el usuario de prueba y su perfil); sin campos vacíos; ninguno trae `password` |
| `GET /api/{users,roles,permissions,profiles}/{id}` (5 de cada uno) | 200 en todos |
| `GET /api/role-permission/role/{id}` (los 4 roles) | 200; 275 registros, todos con `role` y `permission` resueltos |
| `GET /api/role-permission/permission/{id}` | 200 |
| `GET /api/user-role/role/{id}` (los 4 roles) y `/user/{id}` (15 usuarios) | 200; 27 asignaciones (24 copiadas + 3 del usuario de prueba), todas con `user` y `role` resueltos |
| `GET /api/profiles/user/{id}` (15 usuarios) | 11 con 200; 4 usuarios viejos no tienen perfil en la base: 404 "Perfil no encontrado" (dato, no error) |
| `PUT /api/public/security/logout` con una sesión copiada de `db_security` (sin `code2FAExpiration`, `failedAttempts`, `scope` ni `resetTokenId`) | 200 "Sesión cerrada correctamente": el documento viejo se lee y se guarda |

- Los documentos viejos guardan `_class` con los paquetes anteriores al refactor (`backend.ms_security.Models.UserRole`); se leen igual, con el tipo declarado.
- `GET /api/sessions` responde 403 incluso a `admin` y `Security Admin`: **en Atlas no hay ningún permiso de `/api/sessions`**. Es un dato, no un error de código: se concilia con la matriz 5.3 en la fase 6.

## E-1: códigos de error — con un bug (B-6)

| Petición | Esperado | Resultado |
|---|---|---|
| `GET /api/{users,roles,permissions,profiles}/{id inexistente}` | 404 con mensaje del dominio | 404 "Usuario/Rol/Permiso/Perfil no encontrado" ✓ |
| `DELETE /api/roles/{inexistente}`, `PUT /api/permissions/{inexistente}` | 404 | 404 ✓ |
| `POST /api/permissions` duplicado (misma URL y método) | 409 | 409 "El permiso con esas características ya existe" ✓ |
| `POST /api/user-role/...` con un rol que ya tiene | — | 404 "El usuario ya tiene asignado este rol" (B-4, ya conocido) |
| `POST /api/users` con un correo ya registrado | 409 | **201: crea un segundo usuario con el mismo correo** (B-6) |
| `PUT /api/public/security/logout` sin `id` en el cuerpo | 400 | **500** con el cuerpo por defecto de Spring (B-7) |
| `GET /api/users/abc` (id mal formado) | — | 403: `abc` no se cambia por `?` y no coincide con ningún permiso (comportamiento de la regla actual, ADR-013) |

Con el correo repetido, `POST /api/public/security/reset-password` de ese correo responde **500** (`IncorrectResultSizeDataAccessException`), y el login falla igual porque también busca por correo. El usuario duplicado se borró de la base de prueba. En `db_security` no hay correos repetidos hoy.

## L-1: registro sin secretos — parcial

Revisado el log completo de las pruebas anteriores (590 líneas, nivel `DEBUG`):

| Busca | Apariciones |
|---|---|
| JWT (`eyJ…`), cabecera `Authorization` o `Bearer` | 0 |
| Hash PBKDF2 o SHA-256 (64 hexadecimales) | 0 |
| Código 2FA | 0 |
| Contraseña del usuario de prueba | 0 |
| Correo completo | 2, ambas en la traza del 500 de B-6: el mensaje de la excepción de Spring incluye la consulta con el correo. Los logs propios lo enmascaran (`p***@example.com`) |

Falta revisar el log de los flujos de login, 2FA, reset y C-1; se completa en `test/pruebas-auth` y `test/pruebas-clasificator`.

## Rendimiento (R-1)

| Medición | Tiempo |
|---|---|
| Una consulta a Atlas desde esta máquina | 80–210 ms |
| Petición protegida (`GET /api/roles/{id}`) o `authorize` de una ruta de ms-clasificator, usuario con 3 roles | 1,6–1,7 s |
| `authorize` sin token | 0,01 s |
| `GET /api/role-permission/role/{id}` de `admin` (151 registros) | 33 s |

Cada `@DBRef` se carga con una consulta aparte: la autorización hace unas 15 (sesión y su usuario, usuario, permiso, asignaciones con usuario y rol, y `rolePermission` por rol con sus dos referencias), y los listados de `rolePermission` dos por registro. ms-clasificator paga la autorización en cada petición (plan 7.1, condición 6).
