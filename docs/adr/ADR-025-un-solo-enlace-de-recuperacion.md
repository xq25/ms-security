# ADR-025: Un solo enlace de recuperación vigente

- **Estado:** Aceptado
- **Fecha:** 2026-12-14
- **Área:** Seguridad / Autenticación
- **Extiende:** [ADR-014](ADR-014-autenticacion-y-sesiones.md) (S-5: el enlace sirve una vez) y [ADR-022](ADR-022-borrar-un-usuario-con-todo-lo-suyo.md)
- **Origen:** pruebas del front en Docker (2026-12-14)

## Contexto
- Cada vez que se pide recuperar la contraseña se envía un enlace con un token nuevo (5 minutos, `rest.expiration`).
- Cada enlace sirve una sola vez (S-5), pero ninguno anula a los anteriores: si se pide tres veces, los tres correos sirven a la vez.
- Un enlace pedido antes de cambiar la contraseña también seguía sirviendo después del cambio.
- Abrir un enlace crea una sesión de cambio de contraseña de 5 minutos. Esas sesiones seguían abiertas aunque se pidiera o se abriera otro enlace, y cambiar la contraseña solo cerraba la que hizo el cambio: otra podía volver a cambiarla.

## Decisión
1. Colección `password_reset`, un documento por usuario: `{_id: userId, resetId, expiration}` (`PasswordReset`, puerto `PasswordResetRepository`, adaptador Mongo).
2. **Pedir un enlace** guarda el `resetId` del token nuevo y reemplaza al anterior: solo sirve el último que se envió.
3. **Abrir un enlace** (`get-temporal-session`) exige que su `resetId` sea el guardado y que no haya vencido, y lo borra en la misma operación (`findAndRemove`). Así sirve una sola vez, aunque se abra dos veces a la vez. La comprobación anterior ("este `resetId` ya abrió una sesión") se mantiene como segunda barrera.
4. **Cambiar la contraseña**, por cualquier ruta, y **borrar el usuario** borran su documento: un enlace pendiente deja de servir.
5. **Sesiones del usuario** (`UserSessions`):
   - Pedir o abrir un enlace cierra solo las sesiones de recuperar contraseña activas: queda una sola abierta. No cierra las de login, porque cualquiera puede pedir un enlace con un correo ajeno y eso no debe sacar a nadie de sus sesiones.
   - Cambiar la contraseña, por cualquier ruta, cierra **todas** las sesiones activas del usuario, de login y de recuperar contraseña, menos la sesión de login desde la que él mismo hizo el cambio. Si el cambio llega por un enlace, o lo hace un administrador, no se conserva ninguna.
6. El índice TTL `reset_vencido` (`docker/init/mongo-init.js`) hace que Mongo borre los documentos vencidos. Al ser el `_id` el usuario, no hace falta otro índice único.
7. `reset-password` sigue respondiendo lo mismo exista o no el correo (ADR-007).

## Alternativas consideradas
- **Guardar el `resetId` dentro del usuario.** Es más corto, pero mezcla estado de autenticación con el usuario, y el campo podría salir en las respuestas de usuarios ([ADR-009](ADR-009-la-contrasena-nunca-sale.md)).
- **Dejarlo así, porque el enlace vence en 5 minutos.** La ventana es corta, pero varios enlaces vigentes amplían lo que expone un buzón comprometido o un correo reenviado.

## Consecuencias
- El front no cambia: reenviar el correo funciona igual; solo vale el último.
- Antes de desplegar hay que correr `mongo-init.js` para crear el índice TTL (I-14). Sin el índice todo funciona, pero los documentos vencidos no se borran solos.
- Cambiar la contraseña saca al usuario de sus otros dispositivos: el front recibe 401 y vuelve al login.
- Recargar la pantalla del enlace antes de cambiar la contraseña sigue mostrando "Enlace expirado", como antes.
