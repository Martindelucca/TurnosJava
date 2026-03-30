package com.turnos.domain.evento;

import lombok.AllArgsConstructor;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@AllArgsConstructor
public class TurnoSolicitado implements Evento {
    private String turnoId;
    private LocalDateTime fechaHora;
    private String nombrePaciente;
    private String nombreProfesional;
    private LocalDateTime fechaTurno;

    @Override
    public String getTipo() { return "TurnoSolicitado"; }
}