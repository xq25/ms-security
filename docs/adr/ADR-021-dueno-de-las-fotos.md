# ADR-021: Dueño de las fotos

- **Estado:** Aceptado
- **Fecha:** 2026-12-13
- **Área:** Usuarios / Seguridad

## Contexto
- Las fotos de perfil se guardaban como `{uuid}_{nombre original}` en una carpeta local (volumen de Docker), sin registrar quién las subía. El borrado ([ADR-008](ADR-008-pertenencia-de-usuarios-y-perfiles.md), P-6) solo dejaba borrar la foto que estuviera en el perfil propio.
- Problemas de esa misma causa:
  - **B-9:** borrar una foto no limpiaba el perfil, que quedaba apuntando a un 404.
  - **B-10:** una foto subida que no llegó al perfil (el `PUT` falló) ya no la podía borrar su dueño.
  - **P-7:** `PUT /api/profiles/{id}` aceptaba cualquier URL; con P-6, alguien podía apuntar su perfil a la foto de otro y borrarla.
  - Cambiar la foto dejaba la anterior en disco para siempre (el front no la borra).
  - **B-5:** subir un archivo vacío o que no es imagen respondía 500.
- El nombre original del archivo entraba al disco tal cual.

## Decisión
1. **El dueño va en el nombre del archivo:** `{idUsuario}_{uuid}.{extensión}`. La extensión sale del tipo de la imagen; el nombre original ya no se usa.
   - Formatos aceptados: PNG, JPG, GIF y WEBP. Otro tipo de imagen (por ejemplo SVG, que puede llevar scripts y se serviría desde nuestro dominio) → 400 "Solo se permiten imágenes PNG, JPG, GIF o WEBP".
   - El puerto `PhotoStorage` recibe el dueño al guardar y expone `ownerOf(url)` e `isStored(url)`.
2. **Una foto es propia** si la subió el actor (prefijo) o si es la de su perfil (fotos anteriores, sin prefijo). Su dueño la puede borrar aunque no esté en el perfil (B-10). Un administrador sigue pudiendo borrar cualquiera.
3. **Borrar una foto deja sin foto a los perfiles que la usaban** (B-9).
4. **`PUT /api/profiles/{id}`** solo acepta en `photo` una foto subida por el dueño del perfil, la misma que ya tiene o vacío; un administrador, cualquiera. Si no → 400 "La foto no pertenece a este usuario" (P-7).
5. **La foto que el perfil deja** (la cambió o la quitó) se borra del almacenamiento, si está guardada en él y no es de otro usuario. Una URL externa nunca se borra. Si el borrado falla, solo queda en el log.
6. **Archivo vacío o que no es imagen → 400 con `ApiResponse`** (B-5), con los mensajes de antes.

## Alternativas consideradas
- **Colección `photo` con `{url, dueño, fecha}`.** No muestra el id del usuario en la URL pública, pero agrega un repositorio, un índice y la posibilidad de que el archivo y el registro se desincronicen. El id del usuario ya aparece en otras rutas (`/api/users/{id}`), y el prefijo viaja con el archivo, también en el volumen.
- **Barrido periódico de fotos sueltas** (`@Scheduled`). Con el punto 2 el dueño ya puede borrarlas; queda para más adelante si hace falta.

## Consecuencias
- P-7, B-5, B-9 y B-10 corregidos.
- La forma de las respuestas no cambia (`{url}`, `{message}`); solo el nombre del archivo y el 400 de B-5.
- El front no cambia: "Quitar foto" borra el archivo y luego guarda el perfil vacío; con el punto 5, cambiar la foto ya no deja la anterior en disco.
- Las fotos anteriores siguen funcionando: se reconocen por estar en el perfil del dueño.
- Borrar un usuario o su perfil también borra sus fotos: [ADR-022](ADR-022-borrar-un-usuario-con-todo-lo-suyo.md).
