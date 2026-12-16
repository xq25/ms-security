# ADR-027: Registro de paciente para quien entra con OAuth

- **Estado:** Aceptado
- **Fecha:** 2026-12-16
- **Área:** Seguridad / Arquitectura
- **Modifica:** [ADR-014](ADR-014-autenticacion-y-sesiones.md) (S-7: el login OAuth creaba el usuario) y [ADR-016](ADR-016-registros-publicos-de-ms-clasificator.md) (el registro con paciente se extiende a OAuth)
- **Origen:** vacío encontrado en la entrega final

## Contexto
- El registro público crea el usuario con el rol `patient` y su ficha en ms-clasificator (documento, fecha de nacimiento y sexo), todo o nada (ADR-016).
- El primer ingreso con Google, GitHub o Microsoft creaba en cambio un usuario **sin rol y sin ficha**. Entraba al sistema sin poder hacer nada hasta que un administrador lo atendiera. Ningún ADR decidía este caso.
- Asignar `patient` en ese momento no alcanza: los proveedores no entregan los datos de paciente, y un usuario con el rol pero sin ficha rompe las pantallas de paciente.

## Decisión
1. **El login OAuth no crea usuarios.** Si el correo no está registrado, `POST /api/public/security/login/oauth/{google,github,microsoft}` responde `202` sin sesión:
   ```json
   { "success": true, "message": "Completa tu registro",
     "data": { "registrationRequired": true, "email": "ana@gmail.com", "name": "Ana Pérez" } }
   ```
   Si el correo existe con su registro completo, responde `200` con la sesión, como antes. Con un token inválido, `401`.
2. **Ruta nueva** `POST /api/public/security/register/oauth/{google,github,microsoft}` con `{ idToken, document, dob, sex }`:
   - vuelve a verificar el `idToken` con Firebase, así nadie registra un correo que no es suyo; inválido o vencido: `401`;
   - registra con `RegisterUser.registerExternal`, que comparte el núcleo del registro público: usuario **sin contraseña** con el nombre y el correo del proveedor, rol `patient`, ficha en ms-clasificator, perfil vacío, sesión activa y bienvenida;
   - todo o nada: si ms-clasificator rechaza el paciente (`400` con su motivo) o no responde (`503`), se deshace lo creado;
   - éxito: `201` con la sesión.
3. **Usuarios de OAuth anteriores a este ADR:** un usuario **sin contraseña y sin ningún rol** recibe también el `202`, y al completar el registro se le asignan `patient` y su ficha sobre el mismo usuario, sin crear otro ni otro perfil. Si ms-clasificator falla, se le quita el rol, pero el usuario no se borra. Los usuarios que crea un administrador siempre tienen contraseña, así que no entran en este caso.
4. **Solo correos verificados.** `FirebaseIdentityVerifier` rechaza el token que no trae correo o cuyo correo el proveedor no verificó (`email_verified`), tanto en el login como en el registro: responde `401`. Sin esta regla, una cuenta de Microsoft de un directorio propio con el correo de otra persona, sin verificar, entraría como esa persona o registraría su correo antes que ella. El hueco ya existía en el login; la ruta de registro lo ampliaba.
5. La ruta nueva es pública (`/api/public/**`), como el registro. En nginx tiene el mismo límite de intentos que las demás rutas de autenticación (ADR-015).

## Estrategia si no completa el registro
No se guarda nada hasta que envía sus datos, así que no hay estados pendientes ni limpieza:

| Escenario | Qué queda | Qué pasa después |
|---|---|---|
| Cierra la pestaña o abandona el formulario | Nada | El siguiente ingreso con el proveedor vuelve a responder `202` |
| Recarga la página del formulario | Nada (el front guarda el `idToken` solo en memoria) | Vuelve al login |
| El `idToken` vence (1 hora) | Nada | `401` y vuelve al login |
| Luego se registra por la vía normal con el mismo correo | Nada lo impide | Queda como paciente, y después también puede entrar con el proveedor |
| ms-clasificator falla al enviar | Se deshace | Ve el motivo y reintenta |

## Alternativas consideradas
- **Asignar `patient` en el primer ingreso, sin ficha.** El usuario quedaría con el rol pero sin paciente en ms-clasificator, y las pantallas de paciente fallarían. Descartada.
- **Crear el usuario con un estado "registro pendiente".** Obliga a limpiar los abandonados con un vencimiento o una tarea programada, a bloquear las rutas mientras esté pendiente y a explicar cuentas incompletas en la lista de usuarios. Descartada.
- **Dejar el usuario sin rol para que lo atienda un administrador.** Sin código, pero quien entra no puede hacer nada y depende de una persona. Descartada por inconsistente con el registro público.

## Consecuencias
- Registrarse por la vía normal y entrar por primera vez con un proveedor siguen la misma regla: rol `patient` y ficha completa.
- Cambia la respuesta del login OAuth para usuarios nuevos (`202` en lugar de una sesión). El front muestra un formulario de datos de paciente y llama a la ruta nueva.
- Un proveedor que no entregue el correo verificado deja de servir para entrar o registrarse. Google siempre lo verifica; GitHub y Microsoft dependen de la cuenta, y se comprueban con cuentas reales antes de cada entrega.
- **Consecuencia aceptada:** si un administrador le quita todos los roles a un usuario sin contraseña para bloquearlo, esa persona puede volver a entrar con el proveedor y registrarse como paciente. Solo obtiene `patient`, el rol que cualquiera consigue registrándose.
- **Riesgo aceptado, compartido con el registro público:** el rechazo de un documento repetido lo dice ("Ya existe un paciente con el documento: …"). nginx limita los intentos.
- **Riesgo conocido, compartido con el registro público:** si ms-clasificator crea la ficha pero su respuesta se pierde (por ejemplo, un timeout), ms-security deshace el usuario y la ficha queda huérfana; al reintentar con el mismo documento, ms-clasificator responde "documento repetido". Se resolverá una vez y para los dos registros.
