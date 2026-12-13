# ADR-018: Correo único y normalizado

- **Estado:** Aceptado
- **Fecha:** 2026-12-13
- **Área:** Usuarios / Persistencia

## Contexto
- El correo es la identidad del usuario: el login, el reset, OAuth y las rutas `getway` de ms-clasificator lo buscan con `findByEmail`, que espera un solo resultado.
- Solo el registro público comprobaba si el correo existía, y distinguía mayúsculas. `POST /api/users` y `PUT /api/users/{id}` no lo comprobaban (B-6): cualquier paciente podía poner en su usuario el correo de otra persona, y desde ahí el login y el reset de ese correo respondían 500 (`IncorrectResultSizeDataAccessException`). En las pruebas también se registró `JacoboQ92@gmail.com` junto a `jacoboq92@gmail.com`.
- La colección `user` no tiene índice sobre `email`. Revisado el 2026-12-13: en `db_security` (14 usuarios) y en `ms-security-refactor` (29) ningún correo tiene mayúsculas ni espacios, y no hay repetidos aunque se ignoren las mayúsculas.

## Decisión
1. **Forma única del correo:** sin espacios alrededor y en minúsculas (`Email.normalize`, en el dominio de usuario). Se aplica al guardar (`UserService.create`, `createWithoutPassword`, `update`) y al buscar (`UserPersistenceAdapter.findByEmail`). Así la normalización cubre a todos los que buscan por correo sin tocar cada caso de uso.
2. **Comprobación antes de guardar**, en `UserService`:
   - `create` y `createWithoutPassword`: si el correo ya existe → **409** "El correo ya está registrado".
   - `update`: si el correo es de **otro** usuario → **409**, y no se cambia nada. Su propio correo, con otras mayúsculas o espacios, se guarda normalizado.
3. **El registro público sigue respondiendo 400** "El correo ya está registrado", como antes, para no cambiar lo que espera el front; ahora detecta también las variantes de mayúsculas.
4. **Índice único** sobre `user.email` como última barrera ante dos peticiones a la vez. El adaptador traduce `DuplicateKeyException` a 409 con el mismo mensaje.
   - No se activa `spring.data.mongodb.auto-index-creation`: el índice lo crea quien administra la base (mongosh), y pasa al script de inicialización de la fase 6 ([INTEGRACION-PENDIENTE](../refactor/INTEGRACION-PENDIENTE.md), I-7).
   - `findByEmail(null)` no consulta: `{'email': null}` encontraría usuarios sin el campo.
5. Los correos salen hacia el correo **guardado**, no hacia el escrito: el reset enviaba a lo que llegaba en la petición (el login ya usaba el guardado).

## Alternativas consideradas
- **Solo el índice único.** Evita el duplicado, pero la respuesta sería un error de Mongo traducido, sin comprobar antes, y no resuelve las mayúsculas.
- **Índice con collation (insensible a mayúsculas) sin normalizar.** Guarda el correo tal como llega y obliga a usar la misma collation en cada consulta; normalizar es más simple y visible.
- **`@Indexed(unique = true)` con `auto-index-creation`.** Crea índices al arrancar sin control de quien administra la base; si hubiera duplicados, el arranque fallaría.
- **409 también en el registro.** Más coherente, pero cambia lo que muestra el front hoy; se puede revisar con F-1 (distinguir errores en el front).

## Consecuencias
- Nadie puede quitarle el correo a otro usuario: B-6 corregido. Desaparece el 500 del login y del reset por correos repetidos.
- El login, el reset, OAuth y las rutas `getway` aceptan el correo con cualquier combinación de mayúsculas.
- ms-clasificator: `user/email/{correo}` y `user-exist/email/{correo}` responden igual, con la misma forma, y ahora también encuentran las variantes en mayúsculas.
- Si en otra base hubiera correos repetidos o con mayúsculas, crear el índice falla: hay que normalizarlos y resolver los repetidos antes (el script de la fase 6 lo comprueba).
