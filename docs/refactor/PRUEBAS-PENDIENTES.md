# Pruebas manuales pendientes

Lo que las pruebas automáticas no cubren porque necesita los servicios reales: Mongo Atlas, Firebase, reCAPTCHA, ms-notifications, ms-clasificator, el front y el volumen de fotos. Se recorre al final del refactor, con Docker y la colección de Postman, antes de dar por terminado el plan ([criterios de terminado](PLAN-REFACTOR.md#criterios-de-terminado-del-refactor)).

## Cómo se mantiene

- Cada PR que cambie algo de este tipo agrega sus filas aquí, en el mismo PR. Su descripción incluye además la sección "Verificación manual sugerida".
- Las filas están agrupadas por flujo, no por PR, para recorrerlas de una sola vez. La columna Origen dice de qué PR viene cada una.
- Estado: `Pendiente`, `OK (fecha)` o el bug encontrado (con su fila en [bugs-conocidos](../bugs-conocidos.md)). Si un PR posterior cambia el resultado esperado, se edita la fila y se agrega el PR al Origen.
- La evidencia de cada recorrido (comandos y respuestas, sin secretos) queda en [pruebas/](pruebas/), un archivo por rama `test/pruebas-…`. Desde 2026-12-12 se prueba contra la base `ms-security-refactor` ([ADR-017](../adr/ADR-017-base-de-datos-del-refactor.md)).
- Las rutas de `/api/public/security` son las de `AuthController`; las de `getway/security/api` son las de `InternalController` (plan 7.1).

## Auth

| # | Prueba | Cómo | Resultado esperado | Origen | Estado |
|---|---|---|---|---|---|
| A-1 | Registro enviando `defaultRoleId` de admin | `POST /api/public/security/register` | 200 "Usuario registrado correctamente con role por defecto"; el usuario queda solo con el rol patient; se crea su perfil vacío; llega el correo de bienvenida | #16, #24 | OK (2026-12-12). [evidencia](pruebas/auth.md) |
| A-2 | Registro con un correo ya registrado | el mismo `POST` | 400 "El correo ya está registrado"; no se crea nada | #24 | OK (2026-12-12); con mayúsculas registra otro usuario (B-6). [evidencia](pruebas/auth.md) |
| A-3 | Login con captcha real y 2FA | `POST login` (reCAPTCHA del front) → correo con el código (ms-notifications) → `PUT validateCode2FA` | Login: 200 solo con el id de la sesión. 2FA: 200 con la sesión activa. Código incorrecto: 401 "Código 2FA inválido". Contraseña incorrecta o captcha inválido: 401 "Credenciales inválidas". Si el correo con el código no se puede enviar: ver X-1 | #22, #24, `fix/servicios-externos-503` | OK (2026-12-12). [evidencia](pruebas/auth.md) |
| A-4 | Login con Google, GitHub y Microsoft | `POST login/oauth/{google,github,microsoft}` con el `idToken` de Firebase | 200 "Inicio de sesión con … exitoso", sesión activa sin 2FA. La primera vez se crean el usuario y su perfil vacío. Token inválido: 401 "No fue posible autenticar con …" | #22, #24 | Parcial (2026-12-12): Google con usuario existente OK; faltan primera vez, GitHub, Microsoft y token inválido. [evidencia](pruebas/auth.md) |
| A-5 | Recuperar contraseña | `POST reset-password` → enlace del correo → `POST get-temporal-session` | Siempre 200 con el mismo mensaje, exista o no el correo. Con correo existente llega el enlace y abre una sesión (enlace a `localhost:4200`, B-2). Token inválido: 401 "Token inválido o expirado" | #22, #24 | OK (2026-12-12); el enlace vence a los 5 minutos. [evidencia](pruebas/auth.md) |
| A-8 | Cambiar la contraseña desde el enlace de recuperación | Después de F-3 (front): enlace del correo → contraseña nueva → login con la nueva | La nueva entra; la vieja no. Antes de F-3 el front usa el `PUT` general, que ya no cambia la contraseña | `fix/fase-4-contrasena` | Parcial (2026-12-12): OK por la API; desde el front requiere F-3 y F-9. [evidencia](pruebas/auth.md) |
| A-9 | Migración del hash en el login | Con un usuario creado antes de esta rama: ver su `password` en Atlas (64 caracteres hexadecimales), iniciar sesión, volver a mirarlo | Entra normal; el campo pasa a `pbkdf2-sha256$600000$…`. Un segundo login no lo cambia | `fix/s6-pbkdf2` | OK (2026-12-12). [evidencia](pruebas/auth.md) |
| A-10 | Hash nuevo con sal | Registrar dos usuarios con la misma contraseña | Ambos `password` empiezan por `pbkdf2-sha256$` y son distintos; los dos entran | `fix/s6-pbkdf2` | OK (2026-12-12). [evidencia](pruebas/auth.md) |
| A-11 | Tiempo del login | Login con contraseña incorrecta y con un correo inexistente | Los dos tardan parecido (del orden de cientos de milisegundos) y responden el mismo 401 | `fix/s6-pbkdf2` | OK con reserva (2026-12-12): 804 ms y 1,84 s, incluyen reCAPTCHA. [evidencia](pruebas/auth.md) |
| A-12 | Usuario OAuth y login manual | Entrar con Google (usuario nuevo); en Atlas su `password` no existe o es null. Login manual con su correo y `OAUTH_USER`, y con cualquier otra | 401 "Credenciales inválidas" en los dos casos; no llega correo de 2FA | `fix/s7-oauth-sin-contrasena` | Pendiente (necesita una cuenta de Google sin registrar). [evidencia](pruebas/auth.md) |
| A-13 | Usuario OAuth viejo | Con una cuenta OAuth creada antes de esta rama: login manual con `OAUTH_USER` | 401 "Credenciales inválidas"; el login con Google sigue funcionando | `fix/s7-oauth-sin-contrasena` | Parcial (2026-12-12): sin acceso a la cuenta OAuth vieja; `OAUTH_USER` rechazado. [evidencia](pruebas/auth.md) |
| A-14 | Usuario OAuth que pone contraseña | "Olvidé mi contraseña" con el correo de un usuario OAuth, poner una contraseña, login manual con ella | Entra (pasa por 2FA) | `fix/s7-oauth-sin-contrasena` | Pendiente (requiere F-3 y F-9). [evidencia](pruebas/auth.md) |
| A-15 | Código 2FA vencido | Login → esperar más de 5 minutos → ingresar el código del correo | 401 "El código 2FA expiró. Inicia sesión de nuevo."; reintentar con el mismo código responde "Código 2FA inválido" (la sesión ya no existe) | `fix/s4-segundo-factor` | OK (2026-12-12); el mensaje en pantalla requiere F-8. [evidencia](pruebas/auth.md) |
| A-16 | Límite de intentos del 2FA | Login → 4 códigos incorrectos → quinto incorrecto → el código correcto | Los 4 primeros: 401 "Código 2FA inválido". El quinto: 401 "Demasiados intentos. Inicia sesión de nuevo.". El correcto después: "Código 2FA inválido" | `fix/s4-segundo-factor` | OK (2026-12-12). [evidencia](pruebas/auth.md) |
| A-17 | Código de 6 dígitos y un solo uso | Varios logins: los códigos no empiezan siempre por `00`. Validar un código correcto y repetir la misma petición | Primera: 200 con la sesión. Segunda: 401 "Código 2FA inválido" | `fix/s4-segundo-factor` | OK (2026-12-12). [evidencia](pruebas/auth.md) |
| A-18 | El token del login no sirve antes del 2FA | Tomar el token de la sesión pendiente en Atlas (después del login, antes del código) y usarlo en una ruta protegida | 401. Después de validar el código, el mismo token sí sirve | `fix/s3-token-con-sesion` | OK (2026-12-12). [evidencia](pruebas/auth.md) |
| A-19 | Logout revoca en ms-clasificator | Con una sesión activa, cerrar sesión y repetir con el mismo token una petición a ms-clasificator | 401 (ms-clasificator recibe `userId: null` de `authorize`) | `fix/s3-token-con-sesion` | OK (2026-12-12): después del logout ms-clasificator responde 401. [evidencia](pruebas/clasificator.md) |
| A-20 | Tokens anteriores al despliegue | Con el front abierto desde antes del despliegue, navegar | 401 → el front cierra la sesión y vuelve al login | `fix/s3-token-con-sesion` | Parcial (2026-12-12): el backend responde 401 al token viejo; en pantalla sin confirmar. [evidencia](pruebas/front.md) |
| A-21 | Enlace de recuperación de un solo uso | Pedir el enlace, abrirlo, volver a abrir el mismo enlace | Primera vez: sesión (200). Segunda: 401 "Token inválido o expirado" | `fix/s5-reset-limitado` | OK (2026-12-12). [evidencia](pruebas/auth.md) |
| A-22 | La sesión de reset solo cambia la propia contraseña | Con el token de `get-temporal-session`: `GET /api/users/{propio}`, `GET /api/profiles/user/{propio}`, una ruta de ms-clasificator y `PUT /api/users/{otro}/password` | 401 en todas. `PUT /api/users/{propio}/password` sí responde 200 | `fix/s5-reset-limitado` | OK por la API (2026-12-12). [evidencia](pruebas/auth.md) |
| A-23 | Cambiar la contraseña cierra la sesión de reset | Después de A-8, repetir `PUT /api/users/{propio}/password` con el mismo token | 401 | `fix/s5-reset-limitado` | OK por la API (2026-12-12); desde el front requiere F-3 y F-9. [evidencia](pruebas/auth.md) |
| A-24 | El token de una sesión no sirve como enlace | `POST get-temporal-session` con el token de una sesión normal | 401 "Token inválido o expirado" | `fix/s5-reset-limitado` | OK (2026-12-12). [evidencia](pruebas/auth.md) |
| A-6 | Cerrar sesión | `PUT logout` con el id de la sesión | 200 "Sesión cerrada correctamente" y la sesión queda inactiva. Desde `fix/s3-token-con-sesion`, el mismo token responde 401 en cualquier ruta protegida y en `authorize` de ms-clasificator. Id inexistente: 404 "No se encontró la sesión" | #24 | OK (2026-12-12), [evidencia](pruebas/autorizacion.md) |
| A-7 | El token emitido se acepta en las peticiones siguientes | Usar el token de A-3 o A-4 en una ruta protegida | Se acepta: emitir y verificar usan la misma clave JJWT | #22 | OK (2026-12-12): registro y login. [evidencia](pruebas/auth.md) |

## Autorización

| # | Prueba | Cómo | Resultado esperado | Origen | Estado |
|---|---|---|---|---|---|
| Z-1 | Decisión de acceso desde el front | `authorize` y `permissions-validation` con un token de cada rol, desde el navegador | Las mismas respuestas que antes del refactor; sin errores de CORS | #23 | OK (2026-12-12); Doctor ve Datasets (fase 6). [evidencia](pruebas/front.md) |
| Z-2 | Interceptor | Ruta protegida sin token, con token vencido y con un rol sin permiso | 401 "Token inválido o sesión expirada." / 403 "No tienes permiso para realizar esta acción." | #23 | OK (2026-12-12), [evidencia](pruebas/autorizacion.md) |
| Z-3 | Pertenencia de usuarios | Con un usuario que solo tenga `Patient` (o `Doctor`): `GET` y `PUT /api/users/{su id}` y `/{id de otro}`; `GET /api/users/email/{correo de otro}`; `GET /api/users` | Lo propio: 200. Lo ajeno y el listado: 404 "Usuario no encontrado" (si el rol tiene la ruta; si no, 403 del interceptor) | `fix/fase-4-pertenencia` | OK (2026-12-12) con las rutas de la matriz en la base de prueba; B-6 por `PUT`. [evidencia](pruebas/autorizacion.md) |
| Z-4 | Pertenencia de perfiles | Mismo usuario: `GET /api/profiles/user/{su id}` y `/{id de otro}`, `PUT` y `DELETE /api/profiles/{perfil de otro}`, `POST /api/profiles` con el `user` de otro en el cuerpo | Lo propio: 200. Lo ajeno: 404. El `POST` crea el perfil a nombre de quien pide | `fix/fase-4-pertenencia` | OK (2026-12-12); B-8: el `POST` crea un segundo perfil. [evidencia](pruebas/autorizacion.md) |
| Z-5 | Pertenencia de fotos | Mismo usuario: quitar la foto de su perfil desde el front (`resetPhoto`) y `DELETE /api/photos/delete?url={foto de otro}` | La propia se borra. La ajena: 404 "Foto no encontrada" y el archivo sigue en el volumen | `fix/fase-4-pertenencia` | OK (2026-12-12): API ([autorización](pruebas/autorizacion.md)) y pantalla ([evidencia](pruebas/front.md)); B-9 |
| Z-6 | Administradores | Repetir Z-3 a Z-5 con un usuario `admin` y con uno `Security Admin` | Todo responde 200 | `fix/fase-4-pertenencia` | OK (2026-12-12); `GET /api/users/email/?` sin permiso en Atlas (fase 6). [evidencia](pruebas/autorizacion.md) |
| Z-7 | La contraseña no sale en ninguna respuesta | Pestaña Red del navegador: login + 2FA, perfil, lista de usuarios, asignaciones de rol, sesiones | Ninguna respuesta tiene `password` ni el hash. El perfil sigue mostrando nombre y correo | `fix/fase-4-contrasena` | OK (2026-12-12), [evidencia](pruebas/front.md) |
| Z-8 | Guardar el perfil no cambia la contraseña | Editar teléfono o nombre en el perfil y guardar; cerrar sesión; entrar con la contraseña de siempre | Entra con la misma contraseña (P-4) | `fix/fase-4-contrasena` | OK (2026-12-12), [evidencia](pruebas/front.md) |
| Z-9 | Editar un usuario desde la pantalla de administración | Lista de usuarios → editar nombre o correo (el formulario no envía contraseña) | 200 y el usuario actualizado; antes respondía 500 (P-4) | `fix/fase-4-contrasena` | OK (2026-12-12), [evidencia](pruebas/front.md) |
| Z-10 | Ruta nueva de contraseña | `PUT /api/users/{id}/password` con `{"password":"..."}`: propio, de otro (no administrador), vacío | 200 / 404 "Usuario no encontrado" / 400 "La contraseña es obligatoria" | `fix/fase-4-contrasena` | OK (2026-12-12), con I-3 aplicado en la base de prueba. [evidencia](pruebas/autorizacion.md) |

## Persistencia

| # | Prueba | Cómo | Resultado esperado | Origen | Estado |
|---|---|---|---|---|---|
| P-1 | Los datos que ya existen en Atlas se siguen leyendo | Listar y consultar usuarios, roles, permisos, rolePermission, userRole, perfiles y sesiones creados antes del refactor | Se leen sin errores y con todos sus campos (incluidas las referencias `@DBRef`) | #18, #21 | OK (2026-12-12), [evidencia](pruebas/persistencia-errores.md). `/api/sessions` sin permisos en Atlas (fase 6); lentitud: R-1 |

## Fotos

| # | Prueba | Cómo | Resultado esperado | Origen | Estado |
|---|---|---|---|---|---|
| F-1 | Subir y borrar una foto | `POST /api/photos/upload` → abrir la URL devuelta → `DELETE /api/photos/delete?url=…` | La foto se guarda en el volumen de Docker, se sirve por su URL y se borra | #22 | OK (2026-12-12) en local ([fotos](pruebas/fotos.md)) y en el volumen de Docker ([evidencia](pruebas/servicios-externos.md)). B-10 |

## ms-clasificator

| # | Prueba | Cómo | Resultado esperado | Origen | Estado |
|---|---|---|---|---|---|
| C-1 | Rutas `getway` desde ms-clasificator | Flujos de ms-clasificator que usan `{userId}/exist`, `user/email/{email}`, `user-exist/email/{email}`, `assign-role/{doctor,patient}`, `get-name` y `get-email` | Mismas respuestas que antes. Sin `secretKey` o con una incorrecta: 401 | #17, #24 | OK (2026-12-12), en Docker por nginx. [evidencia](pruebas/clasificator.md) |
| C-2 | Borrar un usuario con relación clínica | `DELETE /api/users/{id}` de un doctor o paciente con relación en ms-clasificator, y de uno sin relación | Con relación: 409 "No se puede eliminar el usuario porque tiene un Doctor o Paciente asociado en el sistema". Sin relación: se borra con su perfil y roles. Con ms-clasificator detenido: ver X-5 | #22, `fix/servicios-externos-503` | OK (2026-12-12): 409 con relación, se borra sin ella; quedan sus sesiones (B-11). X-5 aparte. [evidencia](pruebas/clasificator.md) |

## Servicios externos no disponibles

Se prueban deteniendo el contenedor (`docker compose stop <servicio>`) o quitando la red; reCAPTCHA y Firebase, desconectando la red de salida del contenedor de ms-security. ADR-007.

| # | Prueba | Cómo | Resultado esperado | Origen | Estado |
|---|---|---|---|---|---|
| X-1 | Login con ms-notifications detenido | Credenciales y captcha correctos | 503 "No fue posible enviar el código de verificación. Intenta más tarde."; en la colección `session` no queda la sesión pendiente | `fix/servicios-externos-503` | OK en el backend (2026-12-12); el front muestra el mensaje genérico (F-1 de integración). [evidencia](pruebas/servicios-externos.md) |
| X-2 | Recuperar contraseña con ms-notifications detenido | `POST reset-password` con un correo registrado y con uno que no existe | Los dos: el mismo 200 de siempre. En el log, un aviso sin el correo completo | `fix/servicios-externos-503` | OK (2026-12-12); el tiempo distingue el correo registrado. [evidencia](pruebas/servicios-externos.md) |
| X-3 | Registro con ms-notifications detenido | `POST register` | 200 con la sesión; el usuario, su rol y su perfil quedan creados. En el log, un aviso | `fix/servicios-externos-503` | OK (2026-12-12), [evidencia](pruebas/servicios-externos.md) |
| X-4 | Login sin salida a internet (reCAPTCHA y Firebase) | `POST login` y `POST login/oauth/google` | 503 "No fue posible validar el captcha. Intenta más tarde." / 503 "No fue posible verificar la identidad con el proveedor. Intenta más tarde." (no 401) | `fix/servicios-externos-503` | OK (2026-12-12), [evidencia](pruebas/servicios-externos.md) |
| X-5 | Borrar usuario con ms-clasificator detenido | `DELETE /api/users/{id}` | 503 "No fue posible verificar las relaciones clínicas del usuario. Intenta más tarde."; el usuario, su perfil y sus roles siguen en la base (B-1) | `fix/servicios-externos-503` | OK (2026-12-12), [evidencia](pruebas/servicios-externos.md) |

## Errores y registro

| # | Prueba | Cómo | Resultado esperado | Origen | Estado |
|---|---|---|---|---|---|
| E-1 | Códigos de error de la fase 2 | Pedir por id un usuario, rol o permiso inexistente; crear un duplicado | 404 o 409 con `ApiResponse` de error y el mensaje del dominio | #20 | B-6 y B-7 (2026-12-12): el resto OK, [evidencia](pruebas/persistencia-errores.md) |
| E-2 | Correo de otro usuario (B-6) | Con un `Patient`: `PUT /api/users/{su id}` con el correo de otro usuario; con un `admin`: `POST /api/users` con un correo registrado y con el mismo en mayúsculas | 409 "El correo ya está registrado"; en la base no cambia nada y el dueño del correo sigue entrando | `fix/b6-correo-unico` | OK por la API en local (2026-12-13): 409 en los tres casos; nada cambia |
| E-3 | Correo con mayúsculas (B-6) | Login, `reset-password` y `register` con `JacoboQ92@Gmail.com` de un usuario guardado en minúsculas; `PUT` de su propio correo en mayúsculas | Login y reset funcionan sobre ese usuario; el registro responde 400 "El correo ya está registrado"; el `PUT` responde 200 y guarda el correo en minúsculas | `fix/b6-correo-unico` | Parcial (2026-12-13): register 400, `PUT` 200 guardado en minúsculas, reset y `getway` encuentran al usuario; falta el login (captcha) |
| E-4 | Índice único sobre `user.email` | Crear el índice (I-7) e insertar a mano, con mongosh, un usuario con un correo repetido | Mongo lo rechaza (`E11000 duplicate key`) | `fix/b6-correo-unico` | OK en `ms-security-refactor` (2026-12-13): `E11000` |
| E-5 | Datos que faltan (B-7) | `PUT logout` con `{}`; `register` con `{}`, sin correo y sin contraseña; con un `admin`, `POST /api/users` sin correo y sin contraseña; con un `Patient`, `PUT /api/users/{su id}` sin correo | 400 con `ApiResponse` y el mensaje del caso ("El id de la sesión es obligatorio", "Faltan los datos del usuario", "El correo es obligatorio", "La contraseña es obligatoria"); en la base no aparece ningún usuario sin correo y el `Patient` conserva el suyo | `fix/b7-cuerpo-invalido` | OK por la API en local (2026-12-13): 400 en los siete casos; ningún usuario sin correo |
| E-6 | Cuerpo ilegible | Cualquier ruta pública sin cuerpo y con JSON roto (`{roto`) | 400 `ApiResponse` "El cuerpo de la petición no es válido" | `fix/b7-cuerpo-invalido` | OK por la API en local (2026-12-13): logout, login, register, reset y 2FA |
| L-1 | Registro sin secretos | Revisar los logs del contenedor después de A-1 a A-6 y C-1 | No aparecen tokens, la cabecera `Authorization`, códigos 2FA ni hashes de contraseña; los correos van enmascarados | #19 | Parcial (2026-12-12): OK en P-1, E-1, autorización y autenticación (login, 2FA, reset, OAuth), salvo el correo en la traza del 500 de B-6 y en el `DEBUG` del interceptor (URL de `users/email/{correo}`); también en el contenedor después de C-1 ([clasificator](pruebas/clasificator.md)). [Evidencia](pruebas/persistencia-errores.md) |
| L-2 | La sesión sobrevive a un reinicio | Iniciar sesión; `docker compose restart ms-security`; usar la app | Sigue con la misma sesión, sin volver al login (S-2) | `fix/s2-clave-jwt` | OK (2026-12-12), [evidencia](pruebas/servicios-externos.md) |
| L-3 | Sin `JWT_SECRET` no arranca | Quitar `JWT_SECRET` (o dejar uno de menos de 64 caracteres) y arrancar | El contenedor se detiene; el log dice "jwt.secret debe tener al menos 64 bytes…" | `fix/s2-clave-jwt` | OK (2026-12-12), [evidencia](pruebas/servicios-externos.md) |
