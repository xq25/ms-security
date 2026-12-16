# Architecture Decision Records (ADR)

Registro de las decisiones de arquitectura de ms-security. Sigue el mismo esquema que ms-clasificator (`ms-clasificator/docs/adr/README.md`) y la sección 2 del [plan de refactorización](../refactor/PLAN-REFACTOR.md).

- **Numeración propia**, desde `ADR-001`. Una decisión de ms-clasificator se cita así: `ms-clasificator ADR-014`.
- **Un archivo por decisión:** `ADR-NNN-titulo-en-kebab-case.md`.
- **Inmutable después de aceptado:** si la decisión cambia, se crea un ADR nuevo y el viejo pasa a `Reemplazado por ADR-NNN` (o `Modificado por`).
- **Cuándo se escribe:** toda decisión de arquitectura, seguridad, persistencia, contrato de API, dependencias o proceso. Se escribe **antes** de implementar, en estado `Propuesto`, y pasa a `Aceptado` con la aprobación del equipo.
- **Proceso:** explicar y dar un ejemplo → el equipo aprueba → ADR `Aceptado` → implementación en su rama → PR.

## Índice

| # | Título | Estado | Área |
|---|--------|--------|------|
| [001](ADR-001-arquitectura-hexagonal-por-feature.md) | Arquitectura hexagonal organizada por feature | Aceptado | Arquitectura |
| [002](ADR-002-convencion-de-nombres-y-paquetes.md) | Convención de nombres y paquetes; preservar contrato al renombrar | Aceptado | Código |
| [003](ADR-003-politica-de-dependencias.md) | Política de incorporación de dependencias | Aceptado | Gobierno |
| [004](ADR-004-estrategia-de-ramas-e-integracion.md) | Estrategia de ramas, integración vía PR y manejo de decisiones (D-8) | Aceptado | Gobierno |
| [005](ADR-005-estrategia-de-pruebas.md) | Estrategia de pruebas (caracterización primero) | Aceptado | Calidad |
| [006](ADR-006-puertos-de-persistencia.md) | Puertos de persistencia sobre Spring Data Mongo | Aceptado | Persistencia |
| [007](ADR-007-puertos-hacia-servicios-externos.md) | Puertos hacia servicios externos y manejo de sus errores | Aceptado | Arquitectura |
| [008](ADR-008-pertenencia-de-usuarios-y-perfiles.md) | Pertenencia de usuarios y perfiles (D-6) | Aceptado | Seguridad |
| [009](ADR-009-la-contrasena-nunca-sale.md) | La contraseña nunca sale; cambio de contraseña aparte | Aceptado | Seguridad / Contrato de API |
| [010](ADR-010-roles-permisos-y-script-de-inicializacion.md) | Roles, permisos mínimos y script de inicialización (D-1, D-2, D-3, D-7) | Aceptado | Seguridad / Persistencia |
| [011](ADR-011-defense-in-depth.md) | Defense in Depth: controles por capa | Aceptado | Seguridad |
| [012](ADR-012-hash-de-contrasenas.md) | Hash de contraseñas con PBKDF2 y migración en el login (D-4) | Aceptado | Seguridad / Persistencia |
| [013](ADR-013-coincidencia-de-permisos-por-patron.md) | Coincidencia de permisos por patrón de ruta (D-5) | Aceptado | Seguridad |
| [014](ADR-014-autenticacion-y-sesiones.md) | Autenticación y sesiones (S-1…S-5, S-7) | Aceptado | Seguridad |
| [015](ADR-015-endurecimiento.md) | Endurecimiento: límites, registro, sesiones y secreto entre servicios | Aceptado | Seguridad / Infraestructura |
| [016](ADR-016-registros-publicos-de-ms-clasificator.md) | Registros públicos de ms-clasificator (D-9) | Aceptado | Seguridad / Arquitectura |
| [017](ADR-017-base-de-datos-del-refactor.md) | Base de datos del refactor (`ms-security-refactor`) | Aceptado | Persistencia / Pruebas |
| [018](ADR-018-correo-unico-y-normalizado.md) | Correo único y normalizado (B-6) | Aceptado | Usuarios / Persistencia |
| [019](ADR-019-validacion-de-datos-de-entrada.md) | Validación de los datos de entrada (B-7) | Aceptado | API / Usuarios |
| [020](ADR-020-un-perfil-por-usuario.md) | Un perfil por usuario (B-8) | Aceptado | Usuarios / Persistencia |
| [021](ADR-021-dueno-de-las-fotos.md) | Dueño de las fotos (P-7, B-5, B-9, B-10) | Aceptado | Usuarios / Seguridad |
| [022](ADR-022-borrar-un-usuario-con-todo-lo-suyo.md) | Borrar un usuario con todo lo suyo (B-11) | Aceptado | Usuarios / Persistencia |
| [023](ADR-023-referencias-en-bloque.md) | Leer las referencias en bloque (R-1) | Aceptado | Persistencia / Rendimiento |
| [024](ADR-024-errores-inesperados.md) | Errores inesperados con ApiResponse (D-10) | Aceptado | API |
| [025](ADR-025-un-solo-enlace-de-recuperacion.md) | Un solo enlace de recuperación vigente | Aceptado | Seguridad / Autenticación |
| [026](ADR-026-usuarios-fijos.md) | Usuarios fijos en el script de inicialización | Aceptado | Seguridad / Persistencia |
| [027](ADR-027-registro-por-oauth.md) | Registro de paciente para quien entra con OAuth | Aceptado | Seguridad / Arquitectura |

## Plantilla

```markdown
# ADR-XXX: Título

- **Estado:** Propuesto | Aceptado | Reemplazado por ADR-YYY
- **Fecha:** AAAA-MM-DD
- **Área:** Arquitectura | Seguridad | Persistencia | Código | Gobierno | Infraestructura

## Contexto
Qué problema o fuerza motiva la decisión.

## Decisión
Qué se decidió, en concreto.

## Alternativas consideradas
Opciones descartadas y por qué.

## Consecuencias
Qué se gana, qué se pierde, qué queda pendiente.
```
