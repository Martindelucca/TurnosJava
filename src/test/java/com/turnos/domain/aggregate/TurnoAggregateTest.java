package com.turnos.domain.aggregate;

import com.turnos.domain.evento.Evento;
import com.turnos.domain.evento.TurnoCancelado;
import com.turnos.domain.evento.TurnoCompletado;
import com.turnos.domain.evento.TurnoConfirmado;
import com.turnos.domain.evento.TurnoReprogramado;
import com.turnos.domain.evento.TurnoSolicitado;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Reconstrucción del agregado por replay de eventos.
 *
 * <p>Son pruebas puras de dominio: no tocan MongoDB ni levantan el contexto de
 * Spring, así que su resultado no depende del entorno.
 */
class TurnoAggregateTest {

    private static final String TURNO_ID = "turno-1";
    private static final LocalDateTime FECHA_TURNO = LocalDateTime.of(2026, 5, 20, 14, 30);
    private static final LocalDateTime T0 = LocalDateTime.of(2026, 5, 1, 9, 0);

    private static TurnoSolicitado solicitado() {
        return new TurnoSolicitado(TURNO_ID, T0, "Ana Perez", "Dr. Gomez", FECHA_TURNO);
    }

    @Nested
    @DisplayName("Reconstrucción")
    class Reconstruccion {

        @Test
        @DisplayName("TurnoSolicitado deja el agregado en SOLICITADO con todos sus datos")
        void reconstruyeDesdeSolicitado() {
            TurnoAggregate turno = TurnoAggregate.reconstituir(List.of(solicitado()));

            assertEquals(TURNO_ID, turno.getTurnoId());
            assertEquals("Ana Perez", turno.getNombrePaciente());
            assertEquals("Dr. Gomez", turno.getNombreProfesional());
            assertEquals(FECHA_TURNO, turno.getFechaHora());
            assertEquals("SOLICITADO", turno.getEstado());
        }

        @Test
        @DisplayName("Sin eventos el agregado queda vacío, sin estado")
        void sinEventosNoHayEstado() {
            TurnoAggregate turno = TurnoAggregate.reconstituir(List.of());

            assertNull(turno.getTurnoId());
            assertNull(turno.getEstado());
        }
    }

    @Test
    @DisplayName("Confirmación: SOLICITADO -> CONFIRMADO conservando los datos")
    void confirmacion() {
        TurnoAggregate turno = TurnoAggregate.reconstituir(List.of(
                solicitado(),
                new TurnoConfirmado(TURNO_ID, T0.plusHours(1))
        ));

        assertEquals("CONFIRMADO", turno.getEstado());
        assertEquals("Ana Perez", turno.getNombrePaciente());
        assertEquals(FECHA_TURNO, turno.getFechaHora());
    }

    @Test
    @DisplayName("Reprogramación: conserva identidad y datos, y cambia la fecha del turno")
    void reprogramacion() {
        LocalDateTime nuevaFecha = LocalDateTime.of(2026, 6, 3, 11, 0);

        TurnoAggregate turno = TurnoAggregate.reconstituir(List.of(
                solicitado(),
                new TurnoConfirmado(TURNO_ID, T0.plusHours(1)),
                new TurnoReprogramado(TURNO_ID, T0.plusHours(2), nuevaFecha)
        ));

        assertEquals("REPROGRAMADO", turno.getEstado());
        assertEquals(TURNO_ID, turno.getTurnoId());
        assertEquals("Ana Perez", turno.getNombrePaciente());
        assertEquals("Dr. Gomez", turno.getNombreProfesional());
        assertEquals(nuevaFecha, turno.getFechaHora(), "la fecha debe ser la nueva, no la original");
    }

    @Nested
    @DisplayName("Cancelación: comportamiento realmente implementado")
    class Cancelacion {

        @Test
        @DisplayName("Un turno SOLICITADO puede cancelarse")
        void cancelaDesdeSolicitado() {
            TurnoAggregate turno = TurnoAggregate.reconstituir(List.of(
                    solicitado(),
                    new TurnoCancelado(TURNO_ID, T0.plusHours(1), "el paciente no puede asistir")
            ));

            assertEquals("CANCELADO", turno.getEstado());
        }

        @Test
        @DisplayName("El agregado no restringe cancelar un turno ya COMPLETADO")
        void cancelaDespuesDeCompletado() {
            // Documenta la regla vigente: el agregado aplica los eventos sin validar
            // la transición. La unica restriccion real vive en TurnoCommandService,
            // que solo rechaza cancelar un turno ya CANCELADO. Cancelar uno COMPLETADO
            // esta permitido hoy; la prueba fija ese comportamiento para que un cambio
            // futuro sea deliberado y no accidental.
            TurnoAggregate turno = TurnoAggregate.reconstituir(List.of(
                    solicitado(),
                    new TurnoConfirmado(TURNO_ID, T0.plusHours(1)),
                    new TurnoCompletado(TURNO_ID, T0.plusHours(2)),
                    new TurnoCancelado(TURNO_ID, T0.plusHours(3), "cancelacion tardia")
            ));

            assertEquals("CANCELADO", turno.getEstado());
        }
    }

    @Test
    @DisplayName("Event replay: la misma secuencia produce siempre el mismo estado final")
    void replayEsDeterminista() {
        List<Evento> historia = List.of(
                solicitado(),
                new TurnoConfirmado(TURNO_ID, T0.plusHours(1)),
                new TurnoReprogramado(TURNO_ID, T0.plusHours(2), LocalDateTime.of(2026, 6, 3, 11, 0)),
                new TurnoCompletado(TURNO_ID, T0.plusHours(3))
        );

        TurnoAggregate primera = TurnoAggregate.reconstituir(historia);
        TurnoAggregate segunda = TurnoAggregate.reconstituir(historia);

        assertNotSame(primera, segunda, "cada replay construye una instancia nueva");
        assertEquals(primera, segunda, "el estado derivado del historial debe ser identico");
        assertEquals("COMPLETADO", primera.getEstado());
    }

    @Test
    @DisplayName("El orden de los eventos determina el estado final")
    void elOrdenImporta() {
        TurnoConfirmado confirmado = new TurnoConfirmado(TURNO_ID, T0.plusHours(1));
        TurnoCancelado cancelado = new TurnoCancelado(TURNO_ID, T0.plusHours(2), "motivo");

        String terminaCancelado = TurnoAggregate
                .reconstituir(List.of(solicitado(), confirmado, cancelado)).getEstado();
        String terminaConfirmado = TurnoAggregate
                .reconstituir(List.of(solicitado(), cancelado, confirmado)).getEstado();

        assertEquals("CANCELADO", terminaCancelado);
        assertEquals("CONFIRMADO", terminaConfirmado);
    }
}
