# ADR-016: Registros públicos de ms-clasificator

- **Estado:** Aceptado (junto con el ADR-015 de ms-clasificator)
- **Fecha:** 2026-12-08; aceptado el 2026-12-14
- **Área:** Seguridad / Arquitectura
- **Cierra:** D-9, la sección 4.3 del [plan](../refactor/PLAN-REFACTOR.md), C-2 y C-3

## Contexto
- En ms-clasificator, `POST /api/public/internal/register/doctor` y `/register/patient` son públicas y no piden `secretKey`. Cualquiera puede ligar cualquier `userId` a un doctor o paciente nuevo, y el alta pide a ms-security asignar el rol `doctor` o `patient` a ese usuario: una escalada de privilegios entre servicios (prioridad 2 del plan).
- `exist-relation/{userId}` es pública y revela si un `userId` es doctor o paciente.
- El registro del front tiene dos pasos: el registro de ms-security y luego `register/patient`. Desde la fase 5 ese segundo paso falla siempre: ms-security ya asignó `patient` al registrar, ms-clasificator lo pide otra vez y recibe "ya tiene asignado este rol". Además el front manda `{document, years}` y ms-clasificator espera `{document, dob, sex}`.

## Decisión
1. **El paciente lo crea ms-security al registrar.** `POST /api/public/security/register` recibe `{user, patient: {document, dob, sex}}`; `patient` es obligatorio (400 "Faltan los datos del paciente").
   - Orden: usuario → rol `patient` → paciente en ms-clasificator → perfil → sesión → correo de bienvenida.
   - ms-security llama a `POST {clasificator.url}/patients` con la cabecera `secretKey` (puerto `PatientRegistrar`, adaptador `MsClasificatorClient`, [ADR-007](ADR-007-puertos-hacia-servicios-externos.md)).
2. **Si ms-clasificator no crea el paciente, se deshace el registro:** se borran el usuario y su rol, para que la persona pueda volver a intentarlo con el mismo correo.
   - ms-clasificator rechaza los datos (documento repetido o con formato inválido, fecha futura…): 400 con su motivo.
   - ms-clasificator no responde, o rechaza la `secretKey` (configuración): 503 "No fue posible completar el registro. Intenta más tarde.".
3. **ms-clasificator** quita `register/doctor` y `register/patient`, y agrega `POST /api/public/internal/patients`, que exige `secretKey` y crea el paciente **sin** pedir el rol (ms-security ya lo asignó).
4. **El doctor solo lo crea `admin`**, con `POST /api/doctors` (ruta protegida). Nadie se registra como doctor.
5. **`exist-relation/{userId}` exige `secretKey`** (C-3); `MsClasificatorClient` la envía.
   - `exist-relation-doctor`, `exist-relation-patient` y `exists-doctor-in-area` siguen públicas: las llama el front sin secreto. Cerrarlas pide cambiar el front (mejora futura, [plan, sección 10](../refactor/PLAN-REFACTOR.md#10-mejoras-futuras)).
6. **`assign-role` es idempotente:** si el usuario ya tiene el rol, responde 200 con la asignación que existe. Así `admin` puede crear en ms-clasificator el paciente de un usuario que ya era `patient`.

- *Extendido por [ADR-027](ADR-027-registro-por-oauth.md): quien entra por primera vez con Google, GitHub o Microsoft se registra con las mismas reglas, en `register/oauth/{proveedor}`.*

## Alternativas consideradas
- **ms-clasificator exige el token del usuario y crea el vínculo solo para él mismo.** Es posible, porque el registro ya devuelve una sesión activa. Se descarta porque haría que el paciente escriba datos clínicos, en contra del ADR-014 de ms-clasificator ("el paciente solo consulta").
- **Mantener `register/patient` con `secretKey`.** El front no puede guardar el secreto; tendría que pasar por ms-security igual.

## Consecuencias
- El front registra con una sola petición (F-6 en la integración del refactor) y pide fecha de nacimiento y sexo en lugar de los años.
- Orden de despliegue: ms-security, luego ms-clasificator y luego el front. Mientras tanto el registro del front sigue roto como antes de este ADR.
- Si el borrado de la compensación falla, queda un usuario sin paciente: se ve en el log ("Registro deshecho" no aparece) y se borra a mano.
