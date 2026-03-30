package com.turnos.repository;

import com.turnos.domain.proyeccion.TurnoProyeccion;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ProyeccionRepository
        extends MongoRepository<TurnoProyeccion, String> {
}