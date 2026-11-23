package com.agendaSa.medicos.exception;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;

@RestControllerAdvice
public class MedicoExceptionHandler {
    @ExceptionHandler(MedicoNaoEncontradoException.class)
    public ProblemDetail medicoNaoEncontrado(
            MedicoNaoEncontradoException exception, HttpServletRequest request) {
        ProblemDetail problema =
                ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
        problema.setInstance(URI.create(request.getRequestURI()));
        return problema;
    }
}
