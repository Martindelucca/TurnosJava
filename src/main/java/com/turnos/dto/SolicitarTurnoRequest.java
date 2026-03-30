package com.turnos.dto;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class SolicitarTurnoRequest {
    private String nombrePaciente;
    private String nombreProfesional;
    private LocalDateTime fechaTurno;
}