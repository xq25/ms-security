# ADR-003: Política de incorporación de dependencias

- **Estado:** Aceptado
- **Fecha:** 2026-12-08
- **Área:** Gobierno
- **Equivale a:** ms-clasificator ADR-004

## Contexto
ms-security es el servicio de identidad: cada librería nueva amplía su superficie de ataque y de mantenimiento. Varias decisiones del refactor tienen una alternativa con librería (BCrypt, ArchUnit, Testcontainers, limitadores de peticiones) y otra sin ella.

## Decisión
- Ninguna librería, plugin o dependencia nueva (`pom.xml`, imagen Docker base, herramientas de build) se incorpora sin aprobación explícita del responsable del proyecto.
- La propuesta indica el propósito, la alternativa sin la dependencia, la versión exacta y la licencia.
- Toda dependencia aprobada que condicione la arquitectura se registra en un ADR.
- Se prefiere lo que ya trae el JDK o las dependencias actuales (Spring Boot, Spring Data Mongo, JJWT, Firebase Admin, Lombok). Por ejemplo: PBKDF2 de `javax.crypto` ([ADR-012](ADR-012-hash-de-contrasenas.md)), `PathPattern` de Spring Web ([ADR-013](ADR-013-coincidencia-de-permisos-por-patron.md)).

## Alternativas consideradas
- **Permitir dependencias de bajo riesgo sin aprobación.** Se descarta: definir "bajo riesgo" abre discusiones que la regla simple evita.

## Consecuencias
- Algunas mejoras quedan en espera de aprobación: la verificación automática de la regla de dependencia de [ADR-001](ADR-001-arquitectura-hexagonal-por-feature.md) (ArchUnit) y las pruebas de integración con Mongo real (Testcontainers o Mongo embebido).
- Los mappers son manuales.
