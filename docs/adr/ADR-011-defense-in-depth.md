# ADR-011: Defense in Depth: controles por capa

- **Estado:** Aceptado
- **Fecha:** 2026-12-08
- **Área:** Seguridad

## Contexto
Hoy cada control supone que otro ya validó: el interceptor solo mira la ruta y los servicios confían en el interceptor. Un solo error (un permiso mal asignado, un id cambiado en la URL) basta para acceder a datos ajenos ([plan](../refactor/PLAN-REFACTOR.md), sección 4).

## Decisión
Ninguna capa confía en que otra ya validó. Cada control se sostiene solo y se prueba por separado:

| Capa | Control | Hallazgo | ADR |
|---|---|---|---|
| **Borde** (nginx, CORS) | Orígenes CORS explícitos por entorno; límite de peticiones en login, 2FA, reset y registro | S-12 | [015](ADR-015-endurecimiento.md) |
| **Autenticación** | Clave JWT desde secreto; el token corresponde a una sesión activa con 2FA superado; `logout` revoca | S-2, S-3 | [014](ADR-014-autenticacion-y-sesiones.md) |
| | 2FA de 6 dígitos reales, con vencimiento y máximo de intentos | S-4 | [014](ADR-014-autenticacion-y-sesiones.md) |
| | Token de reset de un solo uso, limitado a cambiar la propia contraseña | S-5 | [014](ADR-014-autenticacion-y-sesiones.md) |
| | El registro público asigna siempre `patient` | S-1 | [014](ADR-014-autenticacion-y-sesiones.md) |
| | Usuarios OAuth sin contraseña utilizable | S-7 | [014](ADR-014-autenticacion-y-sesiones.md) |
| **Autorización por ruta** | RBAC con permisos mínimos; negar por defecto; patrones explícitos | S-11 | [010](ADR-010-roles-permisos-y-script-de-inicializacion.md), [013](ADR-013-coincidencia-de-permisos-por-patron.md) |
| **Pertenencia del dato** | `OwnershipPolicy`; recurso ajeno = no encontrado | P-1, P-3, P-6 | [008](ADR-008-pertenencia-de-usuarios-y-perfiles.md) |
| **Datos** | Hash con sal y costo; comparación en tiempo constante; DTOs sin contraseña, tokens ni códigos | S-6, P-2, S-9 | [012](ADR-012-hash-de-contrasenas.md), [009](ADR-009-la-contrasena-nunca-sale.md), [015](ADR-015-endurecimiento.md) |
| **Entre servicios** | `secretKey` desde secreto, comparado en tiempo constante; rutas internas no publicadas por nginx | S-10 | [015](ADR-015-endurecimiento.md) |
| **Registro y auditoría** | Logger sin secretos; la auditoría de eventos de seguridad es una mejora futura | S-8 | [015](ADR-015-endurecimiento.md) |
| **Secretos y configuración** | Credenciales rotadas en el despliegue; sin valores por defecto inseguros en archivos versionados | — | [015](ADR-015-endurecimiento.md) |

## Alternativas consideradas
- **Concentrar la seguridad en el interceptor.** Se descarta: es el modelo actual y es lo que permite los hallazgos P-n.

## Consecuencias
- Hay comprobaciones repetidas a propósito (ruta y pertenencia).
- Cada control tiene su prueba independiente.
