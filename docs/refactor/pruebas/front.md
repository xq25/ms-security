# Pruebas: front (Z-1, Z-5, Z-7, Z-8, Z-9, A-20)

- **Fecha:** 2026-12-12
- **Rama:** `test/pruebas-front`
- **Entorno:** front (`demo-angular-nuevo`) con `ng serve` en `localhost:4200`, ms-security y ms-notifications en local contra `ms-security-refactor` ([ADR-017](../../adr/ADR-017-base-de-datos-del-refactor.md)); ms-clasificator apagado. El responsable recorrió el front en su navegador; las peticiones se comprobaron en el log de ms-security y en la base.
- **Cuentas** (un solo rol cada una, asignado en la base de prueba): `jacoboq92+prueba1@gmail.com` `Patient`, `+prueba2` `Doctor`, `+prueba3` `admin`, `+prueba4` `Security Admin`.

## Resultados

| # | Resultado |
|---|---|
| Z-1 | OK. Login con cada rol sin errores de CORS hacia `127.0.0.1:8080`; `permissions-validation` responde 200 y arma el menú. Menús: `Doctor` → Panel, Mi perfil, Pacientes, Diagnósticos CIE-10, Tipos de imagen y datos clínicos, **Datasets**; `Security Admin` → Panel, Mi perfil, Usuarios, Roles, Permisos; `admin` → incluye Roles. Las llamadas a `127.0.0.1:8081` fallan (`net::ERR_…`): ms-clasificator apagado |
| Z-5 | OK. En Mi perfil, elegir foto y **Guardar** sube la foto (`POST /api/photos/upload`) y la guarda en el perfil; **Quitar foto** la borra del servidor (`DELETE /api/photos/delete`, el archivo desaparece de `uploads/photos`) y al guardar el perfil queda sin foto |
| Z-7 | OK. Por la API, con un usuario `admin` nuevo: `GET /api/users`, `/users/{id}`, `/profiles`, `/profiles/user/{id}`, `/user-role/user/{id}`, `/user-role/role/{id}`, `/roles` y `/permissions` sin `"password"`, sin `pbkdf2` y sin hexadecimales de 64. `/api/sessions` responde 403 (sin permisos en Atlas). El filtro de la pestaña Red del navegador solo busca en los nombres de las peticiones, no en las respuestas |
| Z-8 | OK. Guardar el perfil (teléfono) envía `PUT /api/users/{id}` y `PUT /api/profiles/{id}`; después, el login con la misma contraseña entra. El nombre y el correo no se editan en Mi perfil: el front deshabilita esos campos (`profile.component.html:84` y `:98`) |
| Z-9 | OK. `admin` y `Security Admin` editan el nombre de otro usuario desde Usuarios: `PUT /api/users/{id}` → 200 y el nombre queda guardado |
| A-20 | Parcial. El backend rechazó con 401 ("Firma de JWT inválida", 16 veces a las 13:33) un token firmado con la clave anterior que tenía guardado el navegador, pero en pantalla no se notó la salida al login (pudo ser al abrir el front de Docker en `localhost`) |

## Observaciones

- El front sube la foto solo al pulsar Guardar; elegirla y quitarla antes no llega al backend.
- "Quitar foto" borra el archivo en el servidor en el momento, antes de guardar el perfil: si el usuario no guarda, el perfil queda apuntando a un archivo que ya no existe (B-9).
- `Doctor` ve Datasets en el menú; según la matriz 5.3 (D-3) es un listado de administración de catálogos. Es un dato de Atlas: se concilia en la fase 6.
