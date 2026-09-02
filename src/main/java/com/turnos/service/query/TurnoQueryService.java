package com.turnos.service.query;

import com.turnos.domain.TurnoNoEncontradoException;
import com.turnos.domain.proyeccion.TurnoProyeccion;
import com.turnos.repository.EventoDocumento;
import com.turnos.repository.EventoRepository;
import com.turnos.repository.ProyeccionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TurnoQueryService {

    private final ProyeccionRepository proyeccionRepository;
    private final EventoRepository eventoRepository;

    public List<TurnoProyeccion> listarTodos() {
        return proyeccionRepository.findAll();
    }

    public TurnoProyeccion buscarPorId(String turnoId) {
        return proyeccionRepository.findById(turnoId)
                .orElseThrow(() -> new TurnoNoEncontradoException(turnoId));
    }

    public List<EventoDocumento> verHistorial(String turnoId) {
        return eventoRepository.findByTurnoIdOrderByFechaHora(turnoId);
    }
}