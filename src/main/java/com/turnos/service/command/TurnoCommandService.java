package com.turnos.service.command;

import com.turnos.domain.aggregate.TurnoAggregate;
import com.turnos.domain.evento.*;
import com.turnos.domain.proyeccion.TurnoProyeccion;
import com.turnos.dto.SolicitarTurnoRequest;
import com.turnos.repository.EventoDocumento;
import com.turnos.repository.EventoRepository;
import com.turnos.repository.ProyeccionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TurnoCommandService {

    private final EventoRepository eventoRepository;
    private final ProyeccionRepository proyeccionRepository;

    public TurnoProyeccion solicitarTurno(SolicitarTurnoRequest request) {
        validarSolicitud(request);

        String turnoId = UUID.randomUUID().toString();
        LocalDateTime ahora = LocalDateTime.now();

        // Las fechas del payload se guardan como texto ISO-8601 para que el evento
        // sea autodescriptivo y no dependa de como el driver mapee el tipo.
        guardarEvento(turnoId, "TurnoSolicitado", ahora, Map.of(
                "nombrePaciente", request.getNombrePaciente(),
                "nombreProfesional", request.getNombreProfesional(),
                "fechaTurno", request.getFechaTurno().toString()
        ));

        return actualizarProyeccion(turnoId);
    }

    public TurnoProyeccion confirmarTurno(String turnoId) {
        validarEstado(turnoId, "SOLICITADO", "Solo se puede confirmar un turno SOLICITADO");

        guardarEvento(turnoId, "TurnoConfirmado", LocalDateTime.now(), Map.of());

        return actualizarProyeccion(turnoId);
    }

    public TurnoProyeccion cancelarTurno(String turnoId, String motivo) {
        TurnoAggregate turno = reconstituir(turnoId);
        if (turno.getEstado().equals("CANCELADO")) {
            throw new IllegalStateException("El turno ya está cancelado");
        }

        guardarEvento(turnoId, "TurnoCancelado", LocalDateTime.now(), Map.of(
                "motivo", motivo
        ));

        return actualizarProyeccion(turnoId);
    }

    public TurnoProyeccion reprogramarTurno(String turnoId, LocalDateTime nuevaFecha) {
        validarEstado(turnoId, "CONFIRMADO", "Solo se puede reprogramar un turno CONFIRMADO");

        guardarEvento(turnoId, "TurnoReprogramado", LocalDateTime.now(), Map.of(
                "nuevaFechaHora", nuevaFecha.toString()
        ));

        return actualizarProyeccion(turnoId);
    }

    // --- Métodos privados de infraestructura ---

    /**
     * El payload se arma con {@link Map#of}, que lanza {@link NullPointerException}
     * ante un valor nulo. Sin esta validación, un request incompleto terminaba en un
     * 500 en vez de un 400.
     */
    private static void validarSolicitud(SolicitarTurnoRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("El cuerpo del request es obligatorio");
        }
        if (request.getNombrePaciente() == null || request.getNombrePaciente().isBlank()) {
            throw new IllegalArgumentException("nombrePaciente es obligatorio");
        }
        if (request.getNombreProfesional() == null || request.getNombreProfesional().isBlank()) {
            throw new IllegalArgumentException("nombreProfesional es obligatorio");
        }
        if (request.getFechaTurno() == null) {
            throw new IllegalArgumentException("fechaTurno es obligatoria");
        }
    }

    private void guardarEvento(String turnoId, String tipo,
                               LocalDateTime fechaHora, Map<String, Object> payload) {
        EventoDocumento doc = new EventoDocumento();
        doc.setTurnoId(turnoId);
        doc.setTipo(tipo);
        doc.setFechaHora(fechaHora);
        doc.setPayload(new HashMap<>(payload));
        eventoRepository.save(doc);
    }

    private TurnoProyeccion actualizarProyeccion(String turnoId) {
        TurnoAggregate aggregate = reconstituir(turnoId);

        TurnoProyeccion proyeccion = proyeccionRepository
                .findById(turnoId)
                .orElse(new TurnoProyeccion());

        proyeccion.setTurnoId(aggregate.getTurnoId());
        proyeccion.setEstado(aggregate.getEstado());
        proyeccion.setNombrePaciente(aggregate.getNombrePaciente());
        proyeccion.setNombreProfesional(aggregate.getNombreProfesional());
        proyeccion.setFechaHora(aggregate.getFechaHora());
        proyeccion.setUltimaModificacion(LocalDateTime.now());

        return proyeccionRepository.save(proyeccion);
    }

    private TurnoAggregate reconstituir(String turnoId) {
        List<EventoDocumento> docs = eventoRepository
                .findByTurnoIdOrderByFechaHora(turnoId);

        List<Evento> eventos = docs.stream()
                .map(this::mapearEvento)
                .toList();

        return TurnoAggregate.reconstituir(eventos);
    }

    private void validarEstado(String turnoId, String estadoRequerido, String mensaje) {
        TurnoAggregate turno = reconstituir(turnoId);
        if (!turno.getEstado().equals(estadoRequerido)) {
            throw new IllegalStateException(mensaje);
        }
    }

    private Evento mapearEvento(EventoDocumento doc) {
        Map<String, Object> p = doc.getPayload();
        return switch (doc.getTipo()) {
            case "TurnoSolicitado" -> new TurnoSolicitado(
                    doc.getTurnoId(), doc.getFechaHora(),
                    (String) p.get("nombrePaciente"),
                    (String) p.get("nombreProfesional"),
                    leerFechaHora(p.get("fechaTurno"))
            );
            case "TurnoConfirmado" -> new TurnoConfirmado(
                    doc.getTurnoId(), doc.getFechaHora()
            );
            case "TurnoCancelado" -> new TurnoCancelado(
                    doc.getTurnoId(), doc.getFechaHora(),
                    (String) p.get("motivo")
            );
            case "TurnoReprogramado" -> new TurnoReprogramado(
                    doc.getTurnoId(), doc.getFechaHora(),
                    leerFechaHora(p.get("nuevaFechaHora"))
            );
            case "TurnoCompletado" -> new TurnoCompletado(
                    doc.getTurnoId(), doc.getFechaHora()
            );
            default -> throw new IllegalArgumentException(
                    "Tipo de evento desconocido: " + doc.getTipo()
            );
        };
    }

    /**
     * Lee una fecha del payload persistido.
     *
     * <p>El payload es un {@code Map<String, Object>}: al ir y volver de MongoDB una
     * fecha no necesariamente regresa como {@link LocalDateTime}. El driver la
     * devuelve como {@link Date} porque BSON la almacena como fecha nativa, mientras
     * que los eventos escritos por esta clase la guardan como texto ISO-8601. Este
     * método acepta las tres formas para que el replay no dependa de cómo quedó
     * escrito el evento.
     */
    private static LocalDateTime leerFechaHora(Object valor) {
        return switch (valor) {
            case null -> null;
            case LocalDateTime fecha -> fecha;
            case CharSequence texto -> LocalDateTime.parse(texto);
            case Date fecha -> LocalDateTime.ofInstant(fecha.toInstant(), ZoneId.systemDefault());
            default -> throw new IllegalArgumentException(
                    "Formato de fecha no soportado en el payload: " + valor.getClass().getName()
            );
        };
    }
}