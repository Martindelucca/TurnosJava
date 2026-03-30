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
        String turnoId = UUID.randomUUID().toString();
        LocalDateTime ahora = LocalDateTime.now();

        TurnoSolicitado evento = new TurnoSolicitado(
                turnoId,
                ahora,
                request.getNombrePaciente(),
                request.getNombreProfesional(),
                request.getFechaTurno()
        );

        guardarEvento(turnoId, "TurnoSolicitado", ahora, Map.of(
                "nombrePaciente", request.getNombrePaciente(),
                "nombreProfesional", request.getNombreProfesional(),
                "fechaTurno", request.getFechaTurno()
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
                    (String) p.get("nombreProfesional")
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
                    LocalDateTime.parse((String) p.get("nuevaFechaHora"))
            );
            case "TurnoCompletado" -> new TurnoCompletado(
                    doc.getTurnoId(), doc.getFechaHora()
            );
            default -> throw new IllegalArgumentException(
                    "Tipo de evento desconocido: " + doc.getTipo()
            );
        };
    }
}