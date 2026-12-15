# Pruebas: etapa 6 en Docker (Z-19, Z-23, Z-24, I-1)

- **Fecha:** 2026-12-14
- **Rama:** `test/pruebas-etapa6`
- **Entorno:** `docker compose up -d --build` desde la raíz con el código integrado: ms-security `feat/re-estructuracion` (#56, #57, #58), ms-clasificator `main` (#73), raíz `main` (#5) y front `main` (#16 a #19). ms-security apunta a `ms-security-refactor`. Todas las peticiones pasan por nginx (`http://localhost`). Usuarios de prueba `prueba-etapa6-…@example.com`.

## Z-23: registro con paciente

| Petición | Resultado |
|---|---|
| `register` con `patient` válido | 200 con sesión y token; `exist-relation-patient/{userId}` responde `true` |
| `register` con un documento ya usado | 400 "Ya existe un paciente con el documento: CC…" |
| El mismo correo del caso anterior, con otro documento | 200: el fallo no dejó el usuario creado |
| `register` sin `patient` | 400 "Faltan los datos del paciente" |
| `register` con ms-clasificator detenido (`docker compose stop`) | 503 "No fue posible completar el registro. Intenta más tarde."; en el log, "Registro deshecho" |
| El mismo correo después de `docker compose start ms-clasificator` | 200 |

## Z-24: rutas internas de ms-clasificator

| Petición | Resultado |
|---|---|
| `POST /api/clasificator/api/public/internal/register/patient` y `/register/doctor` | 404 |
| `GET exist-relation/{userId}` sin `secretKey` | 401 "Acceso interno no autorizado" |
| Lo mismo con `secretKey` | 200 `true` |
| `POST /api/public/internal/patients` sin `secretKey` | 401 "Acceso interno no autorizado" |

## I-1: `getway` desde afuera

| Petición | Resultado |
|---|---|
| `GET /api/security/getway/security/api/{id}/exist`, con `secretKey` | 404 de nginx: no llega a ms-security. ms-clasificator la sigue usando por la red interna (el registro de Z-23 la usa para comprobar el usuario) |

## Z-19: límite de intentos (I-12)

| Petición | Resultado |
|---|---|
| 18 `POST login` seguidos desde la misma IP | Los 6 primeros responden 401 "Credenciales inválidas"; del 7 en adelante, 429 "Demasiados intentos. Espera un momento…" con `ApiResponse` |
| `authorize` justo después | 200: no se limita |

Con `rate=10r/m` y `burst=5 nodelay`, nginx deja pasar 1 + 5 peticiones seguidas y después una cada 6 segundos. La fila esperaba 15, por un cálculo equivocado; el comportamiento es el configurado.

## Sin probar aquí

- Z-22 (500 de D-10): Mongo está en Atlas y no se puede detener desde el compose. Queda para provocarlo de otra forma.
- Pantallas del front (F-1 a F-13) y flujos que piden iniciar sesión con captcha y 2FA: se recorren en el navegador.

## Z-22: error inesperado (D-10), 2026-12-14

Mongo está en Atlas, así que el fallo se provocó desconectando el contenedor `ms-security` de la red de Docker (`docker network disconnect`) y llamando por dentro del contenedor (`nc localhost 8080`).

| Petición | Resultado |
|---|---|
| `POST reset-password`, 20 s después de desconectar | A los 31 s (tiempo de selección del driver): 500 `{success:false, message:"Ocurrió un error inesperado. Intenta de nuevo más tarde."}`, sin detalles. En el log, `ERROR … GlobalExceptionHandler : Error inesperado` con la traza |
| La misma petición justo después de reconectar | 200 |

Hallazgo: en el primer intento, enviado justo al desconectar, la petición se quedó esperando una conexión ya abierta del pool y no respondió en 60 s. Al reconectar el servicio siguió normal. El driver no tiene tiempo máximo de lectura configurado; se anota como mejora futura.
