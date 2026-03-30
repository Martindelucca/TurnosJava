package com.turnos.dto;

import lombok.Data;

@Data
public class SolicitarTurnoRequest {
    private String nombrePaciente;
    private String nombreProfesional;
}