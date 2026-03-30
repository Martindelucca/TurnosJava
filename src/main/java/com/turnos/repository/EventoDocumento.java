package com.turnos.repository;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import java.time.LocalDateTime;
import java.util.Map;

@Data
@Document(collection = "eventos")
public class EventoDocumento {

    @Id
    private String id;
    private String turnoId;
    private String tipo;
    private LocalDateTime fechaHora;
    private Map<String, Object> payload;
}