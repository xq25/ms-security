# Pruebas: autenticación (A-1 a A-24)

- **Fecha:** 2026-12-12
- **Rama:** `test/pruebas-auth`
- **Entorno:** ms-security en local contra `ms-security-refactor` ([ADR-017](../../adr/ADR-017-base-de-datos-del-refactor.md)); ms-notifications en local (puerto 5000) enviando correos reales; front (`demo-angular-nuevo`) con `ng serve` en `localhost:4200`; ms-clasificator apagado.
- **Quién hizo qué:** el login manual pasa por reCAPTCHA v3, así que lo hizo el responsable en su navegador. Las comprobaciones (códigos 2FA, sesiones, hashes) se leyeron en la base de prueba y se repitieron por la API.
- **Cuentas:** alias `jacoboq92+prueba1/2/3@gmail.com` (llegan a la bandeja del responsable), registradas para la prueba. Las cuentas reales `jacoboq92@gmail.com` y la de ucaldas ya existían (copiadas de `db_security`) y entran con Google. A `+prueba2` se le puso en la base de prueba un hash SHA-256, como un usuario anterior a S-6.

## Preparación de ms-notifications

En local respondía 500 a todos los envíos: su entorno virtual tenía `google-auth` 2.48 y `confidencial/token.pickle` se creó con una versión más nueva (`No module named 'google.auth._regional_access_boundary_utils'`). Se actualizó a 2.63.5, la que instalaría Docker porque `requirements.txt` no la fija (I-6).

## Resultados

| # | Resultado |
|---|---|
| A-1 | OK. Registro de `+prueba1` y `+prueba3` enviando el `defaultRoleId` de `admin`: 200; quedan solo con `Patient`, con perfil vacío; ms-notifications envió la bienvenida (200) |
| A-2 | OK con un hallazgo. Mismo correo: 400 "El correo ya está registrado". **Con mayúsculas (`JacoboQ92@gmail.com`) registra otro usuario** (B-6); borrado de la base de prueba |
| A-3 | OK. Login de `+prueba1` en el front, código del correo, entra a la aplicación; después cierra sesión desde el front y la sesión queda inactiva |
| A-4 | Parcial. "Iniciar con Google" con `jacoboq92@gmail.com` (usuario existente): sesión sin 2FA. Faltan: primera vez de una cuenta (crea usuario y perfil), la cuenta de ucaldas, GitHub, Microsoft y un token inválido |
| A-5 | OK. `reset-password` responde el mismo 200 exista o no el correo (0,20 s y 0,10 s); el correo llega con el enlace a `localhost:4200` (B-2). El enlace vence a los 5 minutos (`rest.expiration`): abierto a los 15 minutos, el front muestra "Enlace Expirado" |
| A-7 | OK. El token del login sirve en rutas protegidas después del 2FA |
| A-8 | Parcial. Por la API: con la sesión de reset, `PUT /api/users/{propio}/password` cambia la contraseña y el login de `+prueba1` con la nueva entra (pide código). **Desde el front no funciona**: ver F-9 |
| A-9 | OK. `+prueba2` con hash SHA-256: el login lo migra a `pbkdf2-sha256$600000$…`; el segundo login no lo cambia |
| A-10 | OK. `+prueba1` y `+prueba2` con la misma contraseña: los dos `pbkdf2-sha256$600000$…`, distintos |
| A-11 | OK con reserva. Desde el navegador, el `POST login` con contraseña incorrecta tardó 804 ms y con un correo inexistente 1,84 s; los dos 401. El tiempo incluye la verificación de reCAPTCHA con Google, que varía; los dos caminos calculan un PBKDF2 |
| A-12 | Pendiente: necesita una cuenta de Google que no esté registrada |
| A-13 | Parcial. No hay acceso a la cuenta OAuth vieja (`jacobo…@gmail.com`, con el hash de `OAUTH_USER`). Login manual de `jacoboq92@gmail.com` con `OAUTH_USER`: "Credenciales inválidas". El rechazo del hash de `OAUTH_USER` está cubierto en `LoginTest` |
| A-14 | Pendiente: requiere F-3 y F-9 |
| A-15 | OK. Código correcto 10 s después de vencer: 401 "El código 2FA expiró. Inicia sesión de nuevo."; repetirlo: 401 "Código 2FA inválido". El mensaje en pantalla requiere F-8 |
| A-16 | OK. Intentos 1 a 4: "Código 2FA inválido"; 5: "Demasiados intentos. Inicia sesión de nuevo."; el correcto después: "Código 2FA inválido" |
| A-17 | OK. Código de 6 dígitos que no empieza por `00`; válido: 200 y sesión activa; repetido: 401 "Código 2FA inválido" |
| A-18 | OK. Token de la sesión pendiente: 401 en ruta protegida y `userId: null` en `authorize`; después del código, 200 |
| A-21 | OK. Desde el front: el primer clic abre el formulario, el segundo "Enlace Expirado". Por la API: el segundo `get-temporal-session` responde 401 "Token inválido o expirado" |
| A-22 | OK (API). Con el token de la sesión de reset: `GET /api/users/{propio}`, `GET /api/profiles/user/{propio}` y `PUT /api/users/{otro}/password` → 401; `authorize` de una ruta de ms-clasificator → `userId: null`; `PUT /api/users/{propio}/password` → 200. El enlace usado como token de acceso → 401 |
| A-23 | OK (API). Repetir el `PUT` con el mismo token: 401 (la sesión se cerró) |
| A-24 | OK. `get-temporal-session` con el token de una sesión normal: 401 "Token inválido o expirado" |

## Hallazgo: el front no puede usar la sesión de reset (F-9)

`forgot-password.component.ts:103` guarda la sesión de `get-temporal-session` con `saveSession`, la misma del login. Eso avisa a toda la aplicación: el menú y la cabecera piden `permissions-validation` y `/api/profiles/user/{id}`, que la sesión de reset no puede usar desde S-5 (log: "Sesión de recuperar contraseña fuera de su única ruta"). El interceptor del front recibe 401, llama a `logout` y la sesión queda cerrada antes de que el usuario escriba la contraseña. ms-security se comporta como pide ADR-014; el cambio es del front.

## Otras observaciones

- El front tenía guardado un token firmado con la clave anterior a S-2: el backend respondió 401 ("Firma de JWT inválida") y el front volvió al login (comportamiento esperado de A-20).
- Las sesiones de registro, de OAuth y de reset guardan un `code2FA` que no se usa (S-9, fase 7).
- El token JWT lleva `email` y `name` en claro (cualquiera que tenga el token los lee).
- Las dos cuentas reales, que solo han entrado con Google, tienen un hash SHA-256 que no es el de `OAUTH_USER`.

## Registro (L-1)

Log de esta sesión (351 líneas, `DEBUG`), con login, 2FA, reset, OAuth y errores de envío: sin tokens, cabeceras `Authorization`, hashes, contraseñas, códigos 2FA ni correos completos. Los avisos enmascaran el correo (`j***@gmail.com`) y registran solo el tipo de error.
