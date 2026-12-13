# ADR-022: Borrar un usuario con todo lo suyo

- **Estado:** Aceptado
- **Fecha:** 2026-12-13
- **Área:** Usuarios / Persistencia

## Contexto
- `DELETE /api/users/{id}` (en Atlas, solo `admin` y `Security Admin`) borraba el perfil, las asignaciones de rol y el usuario, pero no sus sesiones (B-11, visto en C-2) ni sus fotos del disco (pendiente de [ADR-021](ADR-021-dueno-de-las-fotos.md)). `DELETE /api/profiles/{id}` tampoco borraba la foto del perfil.
- Una sesión huérfana no da acceso: `AuthorizationService` rechaza el token si el usuario ya no existe. Pero guarda el token y el código 2FA de un usuario que ya no está.
- Revisado el 2026-12-13: `db_security` tiene 17 sesiones huérfanas (2 activas) de 312; `ms-security-refactor`, 18 (1 activa) de 347. No hay asignaciones de rol huérfanas.

## Decisión
1. **Borrar un usuario borra también sus sesiones.** `SessionRepository` gana `findByUserId` y `deleteAll`.
2. **Orden del borrado:** primero la comprobación de relación clínica en ms-clasificator (sin cambios: 409, o 503 si no responde, B-1), y si pasa: roles, perfil, sesiones, usuario y por último las fotos.
3. **Fotos del usuario:** se borran todas las que subió (su id en el nombre, `PhotoStorage.deleteOwnedBy`) y la de su perfil si es anterior a ADR-021. Si el disco falla, solo queda en el log: el usuario ya está borrado.
4. **`DELETE /api/profiles/{id}`** borra la foto del perfil, con la regla de ADR-021: si está guardada y no es de otro usuario.
5. **Datos existentes:** las sesiones huérfanas se borran con mongosh en `ms-security-refactor`; el script de inicialización de la fase 6 y `db_security`, si se conserva, hacen lo mismo ([INTEGRACION-PENDIENTE](../refactor/INTEGRACION-PENDIENTE.md), I-9).

## Alternativas consideradas
- **Marcar las sesiones inactivas y conservarlas.** Nada las usa como auditoría, y conservarlas mantiene guardados el token y el código 2FA sin motivo.
- **Borrado en cascada desde Mongo.** Mongo no tiene cascadas entre colecciones; habría que hacerlo igual en la aplicación.

## Consecuencias
- Borrar un usuario no deja datos suyos en la base ni en el disco.
- Mongo no da transacción entre colecciones aquí: si el borrado se corta a la mitad, puede quedar parte de lo suyo. El orden deja al usuario para el final, así que repetir el `DELETE` termina el trabajo.
- La respuesta no cambia. ms-clasificator y el front no cambian.
