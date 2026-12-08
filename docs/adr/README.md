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
