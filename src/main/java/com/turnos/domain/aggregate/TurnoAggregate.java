package com.turnos.domain.aggregate;

import com.turnos.domain.evento.*;
import lombok.Data;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class TurnoAggregate {

    private String turnoId;
    private String estado;
    private String nombrePaciente;
    private String nombreProfesional;
    private LocalDateTime fechaHora;

    // Reconstruye el estado reproduciendo todos los eventos en orden
    public static TurnoAggregate reconstituir(List<Evento> eventos) {
        TurnoAggregate turno = new TurnoAggregate();
        for (Evento evento : eventos) {
            turno.aplicar(evento);
        }
        return turno;
    }

    private void aplicar(Evento evento) {
        if (evento instanceof TurnoSolicitado e) {
            this.turnoId = e.getTurnoId();
            this.nombrePaciente = e.getNombrePaciente();
            this.nombreProfesional = e.getNombreProfesional();
            this.fechaHora = e.getFechaTurno();
            this.estado = "SOLICITADO";
        } else if (evento instanceof TurnoConfirmado) {
            this.estado = "CONFIRMADO";
        } else if (evento instanceof TurnoCancelado) {
            this.estado = "CANCELADO";
        } else if (evento instanceof TurnoReprogramado e) {
            this.fechaHora = e.getNuevaFechaHora();
            this.estado = "REPROGRAMADO";
        } else if (evento instanceof TurnoCompletado) {
            this.estado = "COMPLETADO";
        }
    }
}