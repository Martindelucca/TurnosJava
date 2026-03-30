package com.turnos.domain.evento;

import java.time.LocalDateTime;

public interface Evento {
    String getTurnoId();
    LocalDateTime getFechaHora();
    String getTipo();
}