# ADR-016: Registros públicos de ms-clasificator

- **Estado:** Propuesto (requiere la decisión conjunta con el equipo de ms-clasificator)
- **Fecha:** 2026-12-08
- **Área:** Seguridad / Arquitectura
- **Cierra:** D-9 y la sección 4.3 del [plan](../refactor/PLAN-REFACTOR.md)

## Contexto
En ms-clasificator, `POST /api/public/internal/register/doctor` y `/register/patient` son públicos y no piden `secretKey`. Cualquiera puede ligar cualquier `userId` a un doctor o paciente nuevo, y el alta pide a ms-security asignar el rol `doctor` o `patient` a ese usuario. Es una escalada de privilegios entre servicios (prioridad 2 del plan). El front llama a estas rutas durante el registro.

Además, `exist-relation/**` y `exists-doctor-in-area` son públicos y permiten saber si un `userId` es doctor o paciente.

## Propuesta
1. **Paciente:** el vínculo lo orquesta ms-security. Al registrar un usuario, ms-security llama a ms-clasificator por el canal interno (con `secretKey`) para crear el paciente. El registro ocurre antes de que el usuario tenga sesión (2FA), así que no puede hacerlo con su propio token.
2. **Doctor:** nadie se registra como doctor por sí mismo. Un doctor solo lo crea `admin` con `POST /api/doctors` (ruta protegida).
3. ms-clasificator elimina `register/doctor|patient` de las rutas públicas (o exige `secretKey`).
4. ms-clasificator exige `secretKey` en `exist-relation/**`; ms-security lo envía en `MsClasificatorClient` ([ADR-007](ADR-007-puertos-hacia-servicios-externos.md)).

## Alternativas consideradas
- **ms-clasificator exige el token del usuario y solo crea el vínculo para él mismo.** Requiere que el registro ocurra después del primer inicio de sesión; cambia más el flujo del front.

## Consecuencias
- Es la única parte del refactor que requiere cambiar código en ms-clasificator y en el registro del front.
- Necesita un ADR equivalente en ms-clasificator, y ambos pasan a `Aceptado` juntos.
- Mientras no se resuelva, la escalada sigue abierta: se prioriza junto con S-1 ([ADR-014](ADR-014-autenticacion-y-sesiones.md)).
