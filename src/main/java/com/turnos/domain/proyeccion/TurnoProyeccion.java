package com.turnos.domain.proyeccion;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import java.time.LocalDateTime;

@Data
@Document(collection = "turnos")
public class TurnoProyeccion {

    @Id
    private String turnoId;
    private String estado;
    private String nombrePaciente;
    private String nombreProfesional;
    private LocalDateTime fechaHora;
    private LocalDateTime ultimaModificacion;
}