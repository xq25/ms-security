# ADR-020: Un perfil por usuario

- **Estado:** Aceptado
- **Fecha:** 2026-12-13
- **Área:** Usuarios / Persistencia

## Contexto
- Cada usuario tiene a lo sumo un perfil (teléfono y foto). `GET /api/profiles/user/{id}` busca por usuario y espera un solo resultado.
- `POST /api/profiles` no comprobaba si el usuario ya tenía perfil (B-8): en Atlas lo pueden llamar los cuatro roles, y un segundo perfil hacía responder 500 al `GET` (comprobado en Z-4).
- Un administrador podía crear un perfil sin usuario o con un id que no existe, y `POST /api/users/{u}/profile/{p}` podía darle a alguien un segundo perfil (hoy sin permiso en Atlas, pero el código lo permitía).
- La colección `profile` no tiene índices. Revisado el 2026-12-13: en `db_security` (10 perfiles) y `ms-security-refactor` (29) ningún usuario tiene dos, no hay perfiles sin usuario y 4 usuarios no tienen perfil.

## Decisión
Mismo patrón que [ADR-018](ADR-018-correo-unico-y-normalizado.md):

1. **`ProfileService.create`:**
   - quien no es administrador sigue creando solo el suyo, con el usuario del token (ADR-008);
   - un administrador debe indicar un usuario que exista: sin usuario → **400** "El usuario del perfil es obligatorio"; inexistente → **404** "Usuario no encontrado";
   - si el usuario ya tiene perfil → **409** "El usuario ya tiene un perfil".
2. **`UserService.addProfile`:** si el usuario ya tiene **otro** perfil → 409, con el mismo mensaje.
3. **Índice único parcial** sobre `profile.user.$id`, solo para los perfiles con usuario (`removeProfile` deja perfiles sin usuario, y puede haber varios). El adaptador traduce el duplicado a 409. Lo crea quien administra la base y pasa al script de inicialización de la fase 6 ([INTEGRACION-PENDIENTE](../refactor/INTEGRACION-PENDIENTE.md), I-8).
4. **Sin cambios:** `createEmptyFor` (registro y primer login OAuth, siempre para un usuario nuevo) y `removeProfile`.

## Alternativas consideradas
- **Que `POST` actualice el perfil existente.** Esconde el error del cliente y cambia el significado de la ruta.
- **Solo el índice.** Evita el duplicado, pero sin comprobar antes ni mensaje claro.
- **Librería de migraciones (Mongock) para los índices.** Se presentó y no se aprobó: los índices van en el script de inicialización de la fase 6.

## Consecuencias
- `GET /api/profiles/user/{id}` ya no puede responder 500 por perfiles repetidos.
- El front no cambia: solo llama a `POST` cuando el usuario no tiene perfil. ms-clasificator no usa perfiles.
- Un administrador que cree perfiles por la API debe mandar `user.id`.
