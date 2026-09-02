# Turnos — Event Sourcing con Spring Boot

[![CI](https://github.com/Martindelucca/TurnosJava/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/Martindelucca/TurnosJava/actions/workflows/ci.yml)

API REST de turnos donde el estado no se guarda: **se deriva**. Cada cambio se
registra como un evento inmutable en MongoDB, y el estado actual de un turno se
obtiene reproduciendo su historial completo. La lectura se resuelve contra una
proyección separada del modelo de escritura.

---

## Qué demuestra

- **Event Sourcing** — la fuente de verdad es una secuencia de eventos append-only,
  no una fila mutable.
- **Reconstrucción de agregado mediante replay** — `TurnoAggregate` se arma
  aplicando los eventos en orden; el estado es una función del historial.
- **Separación command/query** — `TurnoCommandService` escribe eventos,
  `TurnoQueryService` sólo lee. No comparten modelo.
- **Proyección de lectura** — una vista desnormalizada (`TurnoProyeccion`) que se
  recalcula tras cada comando, para no hacer replay en cada consulta.
- **MongoDB** como event store y como almacén de la proyección.
- **API REST** con Spring WebMVC.

---

## Arquitectura

```mermaid
flowchart LR
    subgraph escritura["Escritura (command)"]
        API1[POST / PATCH<br/>TurnoController] --> CS[TurnoCommandService]
        CS -->|append| ES[(Event store<br/>coleccion eventos)]
        ES -->|replay| AG[TurnoAggregate]
        AG -->|proyecta| PR[(Proyeccion<br/>coleccion turnos)]
    end

    subgraph lectura["Lectura (query)"]
        API2[GET<br/>TurnoController] --> QS[TurnoQueryService]
        QS --> PR
        QS --> ES
    end
```

El comando nunca lee la proyección para decidir: antes de aceptar una transición
reconstruye el agregado desde los eventos. La proyección existe sólo para servir
lecturas rápidas.

---

## Modelo de eventos

| Evento | Payload propio | Estado resultante | Se emite desde |
|---|---|---|---|
| `TurnoSolicitado` | `nombrePaciente`, `nombreProfesional`, `fechaTurno` | `SOLICITADO` | `POST /api/turnos` |
| `TurnoConfirmado` | — | `CONFIRMADO` | `PATCH /{id}/confirmar` |
| `TurnoCancelado` | `motivo` | `CANCELADO` | `PATCH /{id}/cancelar` |
| `TurnoReprogramado` | `nuevaFechaHora` | `REPROGRAMADO` | `PATCH /{id}/reprogramar` |
| `TurnoCompletado` | — | `COMPLETADO` | *ningún endpoint todavía* |

`TurnoCompletado` está modelado y el agregado sabe aplicarlo, pero **no hay un
comando que lo emita**. Se documenta así a propósito en vez de aparentar que el
ciclo está cerrado.

### Reglas de transición vigentes

- Confirmar exige que el turno esté `SOLICITADO`.
- Reprogramar exige que esté `CONFIRMADO`. Como reprogramar deja el turno en
  `REPROGRAMADO`, hoy no se puede reprogramar dos veces seguidas.
- Cancelar está permitido desde cualquier estado **excepto** `CANCELADO`.

---

## Flujo de ejemplo

```
POST   /api/turnos                  -> TurnoSolicitado    estado: SOLICITADO
PATCH  /api/turnos/{id}/confirmar   -> TurnoConfirmado    estado: CONFIRMADO
PATCH  /api/turnos/{id}/reprogramar -> TurnoReprogramado  estado: REPROGRAMADO
```

En la base quedan **tres documentos en la colección `eventos`**, no un registro
que se fue pisando. El estado `REPROGRAMADO` y la fecha vigente no están escritos
en ningún lado como verdad primaria: salen de aplicar los tres eventos en orden.
Por eso `GET /{id}/historial` puede reconstruir cómo se llegó hasta ahí, y por eso
la proyección puede regenerarse desde cero si se pierde.

---

## Endpoints

| Método | Ruta | Descripción |
|---|---|---|
| `POST` | `/api/turnos` | Solicita un turno. Body JSON con `nombrePaciente`, `nombreProfesional`, `fechaTurno` |
| `PATCH` | `/api/turnos/{id}/confirmar` | Confirma un turno `SOLICITADO` |
| `PATCH` | `/api/turnos/{id}/cancelar?motivo=...` | Cancela un turno. `motivo` es query param obligatorio |
| `PATCH` | `/api/turnos/{id}/reprogramar?nuevaFecha=...` | Reprograma. `nuevaFecha` en ISO-8601 |
| `GET` | `/api/turnos` | Lista la proyección de todos los turnos |
| `GET` | `/api/turnos/{id}` | Devuelve la proyección de un turno |
| `GET` | `/api/turnos/{id}/historial` | Devuelve los eventos crudos del turno, en orden |

Todos los comandos devuelven la proyección resultante. Los errores se responden
como `ProblemDetail`: `400` ante un request inválido, `409` ante una transición no
permitida y `404` si el turno no existe.

El proyecto sirve además una página estática mínima en `/` para probar la API
desde el navegador.

---

## Stack

- Java 21
- Spring Boot 4.1.1
- Spring WebMVC
- Spring Data MongoDB
- MongoDB 8
- Maven (con wrapper)
- JUnit 5 · Mockito

---

## Cómo ejecutar

Levantar MongoDB:

```bash
docker compose up -d
```

Arrancar la aplicación en `http://localhost:8080`:

```bash
./mvnw spring-boot:run
```

En Windows:

```bash
mvnw.cmd spring-boot:run
```

Si ya tenés un MongoDB propio en `localhost:27017`, el `compose.yaml` es
opcional: la configuración por defecto apunta ahí, a la base `turnos_db`.

---

## Ejemplo

Solicitar un turno:

```bash
curl -X POST http://localhost:8080/api/turnos \
  -H "Content-Type: application/json" \
  -d '{"nombrePaciente":"Ana Perez","nombreProfesional":"Dr. Gomez","fechaTurno":"2026-05-20T14:30:00"}'
```

Devuelve la proyección recién construida:

```json
{
  "turnoId": "6f1c...",
  "estado": "SOLICITADO",
  "nombrePaciente": "Ana Perez",
  "nombreProfesional": "Dr. Gomez",
  "fechaHora": "2026-05-20T14:30:00",
  "ultimaModificacion": "2026-05-01T09:00:00"
}
```

Ver el historial de eventos de ese turno:

```bash
curl http://localhost:8080/api/turnos/6f1c.../historial
```

Devuelve los eventos crudos tal como fueron registrados, cada uno con su `tipo`,
su `fechaHora` de ocurrencia y su `payload`.

---

## Tests

```bash
./mvnw verify
```

**No requieren MongoDB.** Las pruebas de dominio son puras y las de servicio usan
repositorios en memoria; el cliente de Mongo del contexto de Spring conecta de
forma perezosa. Por eso el CI corre sin levantar una base.

Comportamiento cubierto:

- **Reconstrucción** — un `TurnoSolicitado` deja el agregado con id, paciente,
  profesional, fecha del turno y estado `SOLICITADO`. Sin eventos, el agregado
  queda vacío.
- **Confirmación y reprogramación** — la reprogramación conserva la identidad y
  los datos del turno, y reemplaza la fecha.
- **Cancelación** — se fija la regla realmente implementada, incluido que hoy nada
  impide cancelar un turno ya completado.
- **Replay determinista** — reproducir la misma secuencia produce siempre el mismo
  estado final, y el orden de los eventos cambia el resultado.
- **Round-trip del payload** — `fechaTurno` se recupera correctamente venga como
  texto ISO-8601, como `java.util.Date` (lo que devuelve MongoDB) o como
  `LocalDateTime`.
- **Transiciones inválidas** — confirmar dos veces, reprogramar sin confirmar y
  cancelar dos veces fallan con el error esperado.
- **Validación de entrada** — un request incompleto se rechaza sin dejar eventos.

---

## Alcance

Es un **proyecto técnico y demostrativo**, escrito para mostrar Event Sourcing y
CQRS de punta a punta en un dominio chico y entendible. No es un sistema de
gestión de clínicas ni pretende serlo.

Queda deliberadamente fuera de alcance: autenticación y autorización,
multi-tenancy, versionado y migración de eventos, snapshots, concurrencia
optimista, reintentos e idempotencia de comandos, notificaciones y reportes. La
proyección se recalcula por replay completo en cada comando, algo razonable con
pocos eventos por turno y que no escalaría sin snapshots.
