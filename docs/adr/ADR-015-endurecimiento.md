# ADR-015: Endurecimiento: límites, registro, sesiones y secreto entre servicios

- **Estado:** Aceptado
- **Fecha:** 2026-12-08
- **Área:** Seguridad / Infraestructura
- **Cierra:** S-8, S-9, S-10, S-12, S-13 y S-16 del [plan](../refactor/PLAN-REFACTOR.md)

## Decisión

### S-8. Registro sin secretos y auditoría
- Se elimina `System.out`; se usa el logger con niveles.
- Nunca se registran tokens, códigos 2FA, contraseñas ni la cabecera `Authorization`.
- Los correos se registran enmascarados (`a***@dominio.com`).
- **Por etapas** (decisión del 2026-12-08):
  - **Fase 2** (`fix/logger-sin-secretos`): registro sin secretos.
  - **Mejora futura** (fuera del alcance de este refactor, decisión del 2026-12-09): la auditoría de eventos de seguridad (quién, cuándo, sobre quién, resultado): inicio de sesión correcto y fallido, 2FA fallido, cambio de contraseña, asignación y retiro de roles, cambios de permisos. Queda abierto dónde se guardaría: un archivo `audit.log` con volumen en el despliegue o una colección `auditLog` en Mongo con TTL. Ver [plan, sección 10](../refactor/PLAN-REFACTOR.md).

### S-9. Sesiones sin secretos
- `GET /api/sessions` y `GET /api/sessions/{id}` responden un DTO sin token ni código 2FA (`SessionSummary`: id, vencimiento, estado, alcance y usuario).
- `POST` y `PUT /api/sessions` se quitan (2026-12-13): permitían fabricar una sesión activa con cualquier token. Una sesión solo nace del login, el registro o la recuperación de contraseña. `DELETE` se queda para cerrar una sesión a la fuerza. Ningún rol recibe estas rutas: no hay pantalla que las use.
- Las respuestas del login, el registro, el 2FA y la sesión temporal siguen con `token` (el cliente lo necesita) y `code2FA`, que ahí lleva una marca de estado y nunca el código.

### S-16. Logout con el token de la propia sesión
- `PUT /api/public/security/logout` exige `Authorization: Bearer <token>` y cierra la sesión de ese token. El id del cuerpo se acepta por compatibilidad y se ignora.
- Sin token, o con uno inválido, vencido o de una sesión ya cerrada: `401`, y no se cierra nada.
- El front debe enviar el token antes de borrarlo (INTEGRACION-PENDIENTE, F-12).

### S-10. `secretKey` entre servicios
- Se compara en tiempo constante (`MessageDigest.isEqual`).
- El valor sale de una variable de entorno o secreto (`MS_SECRET_KEY`); ningún archivo versionado lo trae. Si falta o está vacío, el servicio no arranca y dice qué variable configurar (antes arrancaba y respondía 401 a todo, `fix/f7-secreto-y-limites`).
- El valor no cambia: ms-clasificator no se entera (plan, 7.1, condición 7).
- nginx no publica `getway/security/api/**` hacia el exterior.

### S-12. Límite de intentos
- En nginx (`limit_req`), sin dependencias: `login`, `login/oauth/**`, `validateCode2FA`, `reset-password`, `get-temporal-session` y `register`, por IP.
- **Nunca** sobre `authorize`, `permissions-validation` ni `getway/**`: ms-clasificator llama a `authorize` en cada petición (plan, 7.1, condición 5).
- Valores iniciales (2026-12-13): 10 peticiones por minuto por IP, con margen de 5; se ajustan al probar. Al pasarlo nginx responde `429` con el mismo formato `ApiResponse` (`{success:false, message}`), para que el front muestre el mensaje.
- La configuración está en [INTEGRACION-PENDIENTE](../refactor/INTEGRACION-PENDIENTE.md), I-12.
- El límite por sesión del 2FA está en [ADR-014](ADR-014-autenticacion-y-sesiones.md).

### S-13. Rutas inexistentes que llama el front
- El front llama a `/api/public/security/user-exist/email/{email}` y `/user/email/{email}`, que no existen. Se eliminan del front; ms-security no las agrega.

## Alternativas consideradas
- **Limitador dentro de la aplicación con una librería (Bucket4j o similar).** Requiere aprobar una dependencia y no protege si hay varias instancias sin almacenamiento compartido. nginx cubre el caso sin dependencias.
- **Auditoría en este refactor** (logger `AUDIT` a un archivo con volumen, o colección `auditLog` en Mongo). Se aplaza como mejora futura: el registro sin secretos cubre la necesidad actual y no se quiere un sistema de trazabilidad en este proyecto.

## Consecuencias
- La configuración de nginx del despliegue forma parte del cambio.
- Varios usuarios detrás de una misma IP comparten el límite; los valores se ajustan al probar.
