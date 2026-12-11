# ADR-009: La contraseña nunca sale en una respuesta; cambio de contraseña como acción aparte

- **Estado:** Aceptado
- **Fecha:** 2026-12-08
- **Área:** Seguridad / Contrato de API
- **Cierra:** P-2, P-4 y P-5 del [plan](../refactor/PLAN-REFACTOR.md)

## Contexto
- `User.password` se serializa: el hash sale en `GET /api/users/{id}` y, por `@DBRef`, en `Profile`, `Session` (respuestas de `get-temporal-session` y `validateCode2FA`) y `UserRole` (P-2).
- `PUT /api/users/{id}` vuelve a hashear lo que recibe. El perfil del front reenvía el hash en cada guardado, así que guardar el perfil cambia la contraseña de inicio de sesión (P-4).
- El flujo "olvidé mi contraseña" guarda la contraseña nueva con ese mismo `PUT` (P-5).

## Decisión
1. **DTOs de respuesta sin contraseña.** `UserResponseDTO` no tiene `password`. `ProfileResponseDTO` lleva `userId` (y como mucho `name` y `email`), no el `User` completo. Lo mismo para sesiones y asignaciones de rol.
2. **Red de seguridad** mientras existan entidades en la API: `@JsonProperty(access = WRITE_ONLY)` en `User.password` (viene con Jackson).
3. **`PUT /api/users/{id}`** solo actualiza `name` y `email`; ignora `password` si llega.
4. **`PUT /api/users/{id}/password`** con `{"password": "..."}`: dueño o administrador ([ADR-008](ADR-008-pertenencia-de-usuarios-y-perfiles.md)); hashea una sola vez ([ADR-012](ADR-012-hash-de-contrasenas.md)). Lo usan el perfil y el reset de contraseña, y se da de alta como permiso ([ADR-010](ADR-010-roles-permisos-y-script-de-inicializacion.md)).
5. **Front:** el perfil deja de enviar `password` y el reset usa la ruta nueva. Se coordina en el mismo despliegue.

## Implementación (`fix/fase-4-contrasena`, 2026-12-11)
- **DTOs:** `UserResponse {id, name, email}`, `ProfileResponse`, `SessionResponse` y `UserRoleResponse`, con mappers manuales (`from`). Los usan `UserController`, `ProfileController`, `SessionController`, `UserRoleController` y `AuthController`.
- **`ProfileResponse`** lleva el usuario anidado, `user: {id, name, email}`, en vez de solo `userId`: el front lee `profile.user.id`, `.name` y `.email`, y `session.user.id`. Cumple el punto 1 (sin contraseña, como mucho nombre y correo) sin romper el front. Decisión del 2026-12-11.
- **`SessionResponse`** conserva `token` y `code2FA`: quitarlos de `GET /api/sessions` es S-9, de la fase 7 ([ADR-015](ADR-015-endurecimiento.md)).
- **`InternalController`** (contrato con ms-clasificator) sigue devolviendo las entidades; el `WRITE_ONLY` quita la contraseña sin cambiar nada más.
- **`PUT /api/users/{id}/password`:** responde 200 "Contraseña actualizada correctamente" sin `data`; 400 "La contraseña es obligatoria" si llega vacía; 404 si el usuario no existe o es ajeno.
- **Despliegue (punto 5):** desde esta rama, el reset de contraseña del front no cambia la contraseña hasta que use la ruta nueva (F-3 de [INTEGRACION-PENDIENTE](../refactor/INTEGRACION-PENDIENTE.md)). F-3 es **bloqueante para pasar a `main`**. La ruta nueva también debe darse de alta como permiso (I-3).

## Alternativas consideradas
- **Solo `@JsonIgnore` en la entidad.** Se descarta como solución final: sigue acoplando la API a Mongo. Se usa solo como red de seguridad.
- **Seguir cambiando la contraseña en el `PUT` general si llega.** Se descarta: es lo que causa P-4.

## Consecuencias
- Cambia el contrato con el front: las respuestas dejan de traer `password` y hay una ruta nueva.
- Prueba automática: ninguna respuesta JSON contiene `password`; el `PUT` general no altera la contraseña.
