# ADR-019: Validación de los datos de entrada

- **Estado:** Aceptado
- **Fecha:** 2026-12-13
- **Área:** API / Usuarios

## Contexto
- B-7: `PUT /api/public/security/logout` con `{}` respondía 500 (`findById(null)`: "The given id must not be null").
- Al buscar la causa (2026-12-13) aparecieron más rutas que no revisan lo que reciben:
  - `POST register` con `{}` o sin contraseña, y `POST /api/users` sin contraseña: 500 (`NullPointerException: rawPassword`).
  - `POST register` y `POST /api/users` **sin correo**: creaban un usuario sin correo, con rol, perfil y sesión.
  - `PUT /api/users/{id}` sin correo: guardaba `null` y el usuario perdía el login.
  - Sin cuerpo o con JSON roto, todas las rutas respondían 400 con el cuerpo por defecto de Spring, no con `ApiResponse`.
- Las demás rutas públicas (login, OAuth, reset, 2FA, sesión temporal) ya respondían 401, 200 o 400 con campos vacíos.
- El proyecto no tiene `spring-boot-starter-validation` (`@Valid`, `@NotBlank`), y agregarlo es una dependencia nueva ([ADR-003](ADR-003-politica-de-dependencias.md)).

## Decisión
1. **Comprobaciones a mano en la capa de aplicación**, con `InvalidRequestException` (400, `ApiResponse`). Así valen para todo caso de uso que llegue a ellas, no solo para una ruta.
   - `Logout`: sin `id` o en blanco → "El id de la sesión es obligatorio" (B-7).
   - `RegisterUser`: sin `user` → "Faltan los datos del usuario".
   - `UserService.create`, `createWithoutPassword` y `update`: sin correo o en blanco → "El correo es obligatorio". `create`: sin contraseña o en blanco → "La contraseña es obligatoria" (el mismo mensaje que el cambio de contraseña).
2. **Cuerpo ilegible** (`HttpMessageNotReadableException`: sin cuerpo o JSON roto) → 400 con `ApiResponse` "El cuerpo de la petición no es válido", en `GlobalExceptionHandler`. Los 500 siguen con el cuerpo de Spring (D-10, pendiente con el front).
3. El adaptador de usuarios solo traduce a "El correo ya está registrado" el duplicado de un usuario **con** correo ([ADR-018](ADR-018-correo-unico-y-normalizado.md)); con el punto 1 un usuario sin correo ya no llega a guardarse.
4. **Fuera de alcance:** el formato del correo y la obligatoriedad del nombre. Hoy se aceptan; si se decide exigirlos, se agregan aquí.

## Alternativas consideradas
- **`spring-boot-starter-validation` con `@Valid` en DTOs.** Es lo habitual, pero es una dependencia nueva y obliga a crear DTOs de entrada en rutas que hoy reciben `User` o un `HashMap`. Se puede revisar si se rehacen los contratos de entrada.
- **Validar en los controladores.** Deja sin cubrir a los casos de uso que se llaman desde otro lugar (por ejemplo, OAuth crea usuarios sin pasar por un controlador de usuarios).

## Consecuencias
- No se crean usuarios sin correo y un `PUT` incompleto ya no deja a nadie sin login.
- Los errores por datos que faltan responden 400 con `ApiResponse` y un mensaje que el front puede mostrar.
- Un usuario de OAuth cuyo proveedor no entregue correo (posible en GitHub) recibe 400 en lugar de quedar creado sin correo.
