package com.turnos.domain.evento;

import lombok.AllArgsConstructor;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@AllArgsConstructor
public class TurnoCancelado implements Evento {
    private String turnoId;
    private LocalDateTime fechaHora;
    private String motivo;

    @Override
    public String getTipo() { return "TurnoCancelado"; }
}