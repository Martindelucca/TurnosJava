package com.turnos.domain.evento;

import lombok.AllArgsConstructor;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@AllArgsConstructor
public class TurnoConfirmado implements Evento {
    private String turnoId;
    private LocalDateTime fechaHora;

    @Override
    public String getTipo() { return "TurnoConfirmado"; }
}