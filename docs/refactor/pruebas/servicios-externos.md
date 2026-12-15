# Pruebas: servicios externos y Docker (X-1..X-5, L-2, L-3, F-1)

- **Fecha:** 2026-12-12
- **Rama:** `test/pruebas-servicios-externos`
- **Entorno:**
  - X-1..X-5: ms-security en local contra `ms-security-refactor`, con el servicio caído simulado por configuración, sin detener los contenedores: `--notifications.url=http://127.0.0.1:5999`, `--clasificator.url=http://127.0.0.1:8099/…` y, para X-4, `-Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=9`, que corta la salida HTTPS hacia Google y Firebase pero no la conexión a Atlas.
  - L-2, L-3 y F-1: contenedor `ms-security` de Docker Compose con el código del refactor, I-4 e I-5 aplicados, por nginx.

## Resultados

| # | Resultado |
|---|---|
| X-1 | OK en el backend. Login en el front con `+prueba1` (3 intentos): captcha y credenciales válidos, el envío del código falla (`WARN … Error al enviar correo a j***@gmail.com: ResourceAccessException`), se responde 503 y no queda sesión pendiente (las sesiones del usuario siguen en 8). El front muestra "Credenciales incorrectas o captcha inválido": no distingue el 503 (F-1 de integración) |
| X-2 | OK. `reset-password` con un correo registrado y con uno inexistente: el mismo 200 "Si tu correo está registrado…". En el log, `WARN No se pudo enviar el enlace de recuperación de contraseña` y el correo enmascarado. Tiempos: 967 ms el registrado, 94 ms el inexistente (ver observaciones) |
| X-3 | OK. `register` → 200 con la sesión; el usuario queda con `Patient` y su perfil. En el log, `WARN No se pudo enviar el correo de bienvenida` |
| X-4 | OK. `login` → 503 "No fue posible validar el captcha. Intenta más tarde."; `login/oauth/google` con un token bien formado → 503 "No fue posible verificar la identidad con el proveedor. Intenta más tarde." (`WARN Firebase no disponible: no se pudieron obtener las claves públicas`). Un token mal formado se rechaza antes de salir a internet: 401 "No fue posible autenticar con Google" |
| X-5 | OK. `DELETE /api/users/{id}` → 503 "No fue posible verificar las relaciones clínicas del usuario. Intenta más tarde."; el usuario, su rol y su perfil siguen en la base |
| L-2 | OK. Usuario registrado por nginx; después de `docker compose restart ms-security` el mismo token sigue respondiendo 200 |
| L-3 | OK. `docker compose run` con `JWT_SECRET` de 8 caracteres y vacío: el contenedor no arranca (exit 1) y el log dice "jwt.secret debe tener al menos 64 bytes para HS512 (tiene 8)" / "(tiene 0)" |
| F-1 | OK en Docker. La foto subida queda en el volumen `ms_security_photos` (`/app/uploads/photos`), se sirve por nginx en la URL devuelta (`http://localhost/api/security/photos/…`, 200 `image/png`); al borrarla, el archivo desaparece del volumen y la URL da 404. Antes de guardarla en el perfil, su dueño no la puede borrar: 404 "Foto no encontrada" (B-10) |

## Observaciones

- **X-2 por tiempo:** la respuesta es igual, pero el tiempo delata si el correo existe (967 ms frente a 94 ms), como en A-11.
