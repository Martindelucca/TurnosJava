package com.turnos.domain.evento;

import lombok.AllArgsConstructor;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@AllArgsConstructor
public class TurnoReprogramado implements Evento {
    private String turnoId;
    private LocalDateTime fechaHora;
    private LocalDateTime nuevaFechaHora;

    @Override
    public String getTipo() { return "TurnoReprogramado"; }
}