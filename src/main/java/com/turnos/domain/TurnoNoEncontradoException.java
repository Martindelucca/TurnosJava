package com.turnos.domain;

/** Se pidio un turno que no existe en la proyeccion de lectura. */
public class TurnoNoEncontradoException extends RuntimeException {

    public TurnoNoEncontradoException(String turnoId) {
        super("Turno no encontrado: " + turnoId);
    }
}
