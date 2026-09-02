package com.turnos.controller;

import com.turnos.domain.TurnoNoEncontradoException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Traduce las excepciones del dominio a códigos HTTP.
 *
 * <p>Sin esto, una transición inválida, un turno inexistente o un request mal
 * formado terminaban todos como 500, sin distinguir un error del cliente de una
 * falla del servidor.
 */
@RestControllerAdvice
public class ManejadorDeErrores {

    /** Request inválido: falta un campo obligatorio o la fecha no es ISO-8601. */
    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail requestInvalido(IllegalArgumentException e) {
        return detalle(HttpStatus.BAD_REQUEST, "Request inválido", e.getMessage());
    }

    /**
     * Transición no permitida por la máquina de estados: por ejemplo confirmar un
     * turno que no está SOLICITADO. Es un conflicto con el estado actual, no un
     * request mal formado.
     */
    @ExceptionHandler(IllegalStateException.class)
    public ProblemDetail transicionInvalida(IllegalStateException e) {
        return detalle(HttpStatus.CONFLICT, "Transición inválida", e.getMessage());
    }

    /** El turno no existe en la proyección de lectura. */
    @ExceptionHandler(TurnoNoEncontradoException.class)
    public ProblemDetail noEncontrado(TurnoNoEncontradoException e) {
        return detalle(HttpStatus.NOT_FOUND, "Turno no encontrado", e.getMessage());
    }

    private static ProblemDetail detalle(HttpStatus estado, String titulo, String mensaje) {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(estado, mensaje);
        problema.setTitle(titulo);
        return problema;
    }
}
