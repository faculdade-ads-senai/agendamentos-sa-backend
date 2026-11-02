package com.agendaSa.agendas.exception;

import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice
public class AgendaExceptionHandler {
    @ExceptionHandler(AgendaException.class)
    public ProblemDetail tratar(AgendaException ex) {
        return ProblemDetail.forStatusAndDetail(ex.getStatus(), ex.getMessage());
    }
}
