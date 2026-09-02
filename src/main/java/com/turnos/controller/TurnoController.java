package com.turnos.controller;

import com.turnos.domain.proyeccion.TurnoProyeccion;
import com.turnos.dto.SolicitarTurnoRequest;
import com.turnos.repository.EventoDocumento;
import com.turnos.service.command.TurnoCommandService;
import com.turnos.service.query.TurnoQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;

@RestController
@RequestMapping("/api/turnos")
@RequiredArgsConstructor
public class TurnoController {

    private final TurnoCommandService commandService;
    private final TurnoQueryService queryService;

    @PostMapping
    public ResponseEntity<TurnoProyeccion> solicitar(
            @RequestBody SolicitarTurnoRequest request) {
        return ResponseEntity.ok(commandService.solicitarTurno(request));
    }

    @PatchMapping("/{id}/confirmar")
    public ResponseEntity<TurnoProyeccion> confirmar(@PathVariable String id) {
        return ResponseEntity.ok(commandService.confirmarTurno(id));
    }

    @PatchMapping("/{id}/cancelar")
    public ResponseEntity<TurnoProyeccion> cancelar(
            @PathVariable String id,
            @RequestParam String motivo) {
        return ResponseEntity.ok(commandService.cancelarTurno(id, motivo));
    }

    @PatchMapping("/{id}/reprogramar")
    public ResponseEntity<TurnoProyeccion> reprogramar(
            @PathVariable String id,
            @RequestParam String nuevaFecha) {
        LocalDateTime fecha;
        try {
            fecha = LocalDateTime.parse(nuevaFecha);
        } catch (DateTimeParseException e) {
            // Sin este catch, una fecha mal formada termina en 500 en vez de 400.
            throw new IllegalArgumentException(
                    "nuevaFecha debe tener formato ISO-8601, por ejemplo 2026-05-20T14:30:00", e);
        }
        return ResponseEntity.ok(commandService.reprogramarTurno(id, fecha));
    }

    @GetMapping
    public ResponseEntity<List<TurnoProyeccion>> listar() {
        return ResponseEntity.ok(queryService.listarTodos());
    }

    @GetMapping("/{id}")
    public ResponseEntity<TurnoProyeccion> buscar(@PathVariable String id) {
        return ResponseEntity.ok(queryService.buscarPorId(id));
    }

    @GetMapping("/{id}/historial")
    public ResponseEntity<List<EventoDocumento>> historial(@PathVariable String id) {
        return ResponseEntity.ok(queryService.verHistorial(id));
    }
}
