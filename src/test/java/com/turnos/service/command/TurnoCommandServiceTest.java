package com.turnos.service.command;

import com.turnos.domain.proyeccion.TurnoProyeccion;
import com.turnos.dto.SolicitarTurnoRequest;
import com.turnos.repository.EventoDocumento;
import com.turnos.repository.EventoRepository;
import com.turnos.repository.ProyeccionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Comportamiento de {@link TurnoCommandService} sobre un event store en memoria.
 *
 * <p>Los repositorios se reemplazan por fakes respaldados por colecciones, así que
 * las pruebas no necesitan MongoDB y son deterministas.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TurnoCommandServiceTest {

    private static final LocalDateTime FECHA_TURNO = LocalDateTime.of(2026, 5, 20, 14, 30);

    @Mock
    private EventoRepository eventoRepository;

    @Mock
    private ProyeccionRepository proyeccionRepository;

    private TurnoCommandService servicio;
    private List<EventoDocumento> eventStore;
    private Map<String, TurnoProyeccion> proyecciones;

    @BeforeEach
    void prepararFakes() {
        eventStore = new ArrayList<>();
        proyecciones = new HashMap<>();

        when(eventoRepository.save(any(EventoDocumento.class))).thenAnswer(invocacion -> {
            EventoDocumento doc = invocacion.getArgument(0);
            eventStore.add(doc);
            return doc;
        });
        // El sort es estable, asi que dos eventos con la misma marca temporal
        // conservan el orden de insercion y el replay no se vuelve ambiguo.
        when(eventoRepository.findByTurnoIdOrderByFechaHora(anyString())).thenAnswer(invocacion -> {
            String turnoId = invocacion.getArgument(0);
            return eventStore.stream()
                    .filter(doc -> turnoId.equals(doc.getTurnoId()))
                    .sorted(Comparator.comparing(EventoDocumento::getFechaHora))
                    .toList();
        });

        when(proyeccionRepository.findById(anyString()))
                .thenAnswer(invocacion -> Optional.ofNullable(proyecciones.get(invocacion.<String>getArgument(0))));
        when(proyeccionRepository.save(any(TurnoProyeccion.class))).thenAnswer(invocacion -> {
            TurnoProyeccion proyeccion = invocacion.getArgument(0);
            proyecciones.put(proyeccion.getTurnoId(), proyeccion);
            return proyeccion;
        });

        servicio = new TurnoCommandService(eventoRepository, proyeccionRepository);
    }

    private static SolicitarTurnoRequest request() {
        SolicitarTurnoRequest request = new SolicitarTurnoRequest();
        request.setNombrePaciente("Ana Perez");
        request.setNombreProfesional("Dr. Gomez");
        request.setFechaTurno(FECHA_TURNO);
        return request;
    }

    private EventoDocumento unicoEvento(String tipo) {
        return eventStore.stream()
                .filter(doc -> tipo.equals(doc.getTipo()))
                .reduce((a, b) -> { throw new AssertionError("se esperaba un solo " + tipo); })
                .orElseThrow(() -> new AssertionError("no se registro ningun " + tipo));
    }

    @Test
    @DisplayName("solicitar registra un TurnoSolicitado con el payload completo")
    void solicitarGeneraElEventoCorrecto() {
        TurnoProyeccion proyeccion = servicio.solicitarTurno(request());

        assertEquals(1, eventStore.size(), "solicitar debe registrar exactamente un evento");
        EventoDocumento evento = unicoEvento("TurnoSolicitado");
        assertEquals("Ana Perez", evento.getPayload().get("nombrePaciente"));
        assertEquals("Dr. Gomez", evento.getPayload().get("nombreProfesional"));
        assertEquals(FECHA_TURNO.toString(), evento.getPayload().get("fechaTurno"));
        assertNotNull(evento.getTurnoId());

        assertEquals("SOLICITADO", proyeccion.getEstado());
    }

    @Test
    @DisplayName("Regresion: la reconstruccion recupera fechaTurno del payload persistido")
    void reconstruccionRecuperaFechaTurno() {
        // El defecto original reconstruia TurnoSolicitado sin fechaTurno, de modo que
        // el agregado quedaba con fechaHora nula y la proyeccion perdia la fecha.
        TurnoProyeccion proyeccion = servicio.solicitarTurno(request());

        assertEquals(FECHA_TURNO, proyeccion.getFechaHora(),
                "la proyeccion debe exponer la fecha del turno reconstruida desde el evento");
    }

    @Test
    @DisplayName("Regresion: el replay tolera fechaTurno como texto ISO, Date o LocalDateTime")
    void reconstruccionToleraLosFormatosDelPayload() {
        // MongoDB devuelve las fechas del payload como java.util.Date, mientras que
        // esta aplicacion las escribe como texto ISO-8601. El replay debe funcionar
        // con ambas, y con el objeto en memoria de un fake.
        Object[] formatos = {
                FECHA_TURNO.toString(),
                Date.from(FECHA_TURNO.atZone(ZoneId.systemDefault()).toInstant()),
                FECHA_TURNO
        };

        for (Object formato : formatos) {
            eventStore.clear();
            proyecciones.clear();

            EventoDocumento doc = new EventoDocumento();
            doc.setTurnoId("turno-formato");
            doc.setTipo("TurnoSolicitado");
            doc.setFechaHora(LocalDateTime.of(2026, 5, 1, 9, 0));
            doc.setPayload(new HashMap<>(Map.of(
                    "nombrePaciente", "Ana Perez",
                    "nombreProfesional", "Dr. Gomez",
                    "fechaTurno", formato
            )));
            eventStore.add(doc);

            TurnoProyeccion proyeccion = servicio.confirmarTurno("turno-formato");

            assertEquals(FECHA_TURNO, proyeccion.getFechaHora(),
                    "fallo con el payload de tipo " + formato.getClass().getSimpleName());
        }
    }

    @Test
    @DisplayName("confirmar exige que el turno este SOLICITADO")
    void confirmarRespetaElEstadoPrevio() {
        TurnoProyeccion solicitado = servicio.solicitarTurno(request());
        String turnoId = solicitado.getTurnoId();

        TurnoProyeccion confirmado = servicio.confirmarTurno(turnoId);
        assertEquals("CONFIRMADO", confirmado.getEstado());

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> servicio.confirmarTurno(turnoId),
                "no se puede confirmar dos veces");
        assertEquals("Solo se puede confirmar un turno SOLICITADO", error.getMessage());
    }

    @Test
    @DisplayName("reprogramar persiste la nueva fecha y la refleja en la proyeccion")
    void reprogramarPersisteNuevaFecha() {
        LocalDateTime nuevaFecha = LocalDateTime.of(2026, 6, 3, 11, 0);
        String turnoId = servicio.solicitarTurno(request()).getTurnoId();
        servicio.confirmarTurno(turnoId);

        TurnoProyeccion reprogramado = servicio.reprogramarTurno(turnoId, nuevaFecha);

        assertEquals("REPROGRAMADO", reprogramado.getEstado());
        assertEquals(nuevaFecha, reprogramado.getFechaHora());
        assertEquals(nuevaFecha.toString(), unicoEvento("TurnoReprogramado").getPayload().get("nuevaFechaHora"));
        assertEquals("Ana Perez", reprogramado.getNombrePaciente(), "la identidad se conserva");
    }

    @Test
    @DisplayName("reprogramar sin confirmar primero es una transicion invalida")
    void reprogramarExigeConfirmacionPrevia() {
        String turnoId = servicio.solicitarTurno(request()).getTurnoId();

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> servicio.reprogramarTurno(turnoId, LocalDateTime.of(2026, 6, 3, 11, 0)));
        assertEquals("Solo se puede reprogramar un turno CONFIRMADO", error.getMessage());
    }

    @Test
    @DisplayName("cancelar dos veces es una transicion invalida")
    void cancelarDosVecesFalla() {
        String turnoId = servicio.solicitarTurno(request()).getTurnoId();
        assertEquals("CANCELADO", servicio.cancelarTurno(turnoId, "el paciente no puede asistir").getEstado());

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> servicio.cancelarTurno(turnoId, "otro motivo"));
        assertEquals("El turno ya está cancelado", error.getMessage());
    }

    @Test
    @DisplayName("Un request incompleto se rechaza como argumento invalido, no como error del servidor")
    void requestIncompletoEsRechazado() {
        SolicitarTurnoRequest sinFecha = request();
        sinFecha.setFechaTurno(null);
        assertThrows(IllegalArgumentException.class, () -> servicio.solicitarTurno(sinFecha));

        SolicitarTurnoRequest sinPaciente = request();
        sinPaciente.setNombrePaciente("   ");
        assertThrows(IllegalArgumentException.class, () -> servicio.solicitarTurno(sinPaciente));

        assertEquals(0, eventStore.size(), "un request invalido no debe dejar eventos");
    }

    @Test
    @DisplayName("El historial completo determina el estado: solicitado, confirmado y reprogramado")
    void secuenciaCompleta() {
        LocalDateTime nuevaFecha = LocalDateTime.of(2026, 6, 3, 11, 0);
        String turnoId = servicio.solicitarTurno(request()).getTurnoId();
        servicio.confirmarTurno(turnoId);
        TurnoProyeccion resultado = servicio.reprogramarTurno(turnoId, nuevaFecha);

        assertEquals(3, eventStore.size());
        assertEquals(List.of("TurnoSolicitado", "TurnoConfirmado", "TurnoReprogramado"),
                eventStore.stream().map(EventoDocumento::getTipo).toList());
        assertEquals("REPROGRAMADO", resultado.getEstado());
        assertEquals(nuevaFecha, resultado.getFechaHora());
    }
}
