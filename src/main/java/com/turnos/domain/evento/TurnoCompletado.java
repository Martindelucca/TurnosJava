package com.turnos.domain.evento;

import lombok.AllArgsConstructor;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@AllArgsConstructor
public class TurnoCompletado implements Evento {
    private String turnoId;
    private LocalDateTime fechaHora;

    @Override
    public String getTipo() { return "TurnoCompletado"; }
}