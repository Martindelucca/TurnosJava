package com.turnos.repository;

import org.springframework.data.mongodb.repository.MongoRepository;
import java.util.List;

public interface EventoRepository
        extends MongoRepository<EventoDocumento, String> {

    List<EventoDocumento> findByTurnoIdOrderByFechaHora(String turnoId);
}