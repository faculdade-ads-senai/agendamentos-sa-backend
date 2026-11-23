package com.agendaSa.shared.exception;

import jakarta.validation.ConstraintViolationException;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.*;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.Map;

/** Validações compartilhadas somente pelos controllers de médicos e agenda. */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(
        basePackages = {"com.agendaSa.medicos.controller", "com.agendaSa.agendas.controller"})
public class ValidacaoProfissionaisExceptionHandler extends ResponseEntityExceptionHandler {
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            org.springframework.http.converter.HttpMessageNotReadableException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        return handleExceptionInternal(
                ex,
                ProblemDetail.forStatusAndDetail(
                        status, "Corpo da requisicao invalido ou campo nao permitido."),
                headers,
                status,
                request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail validacaoService(ConstraintViolationException exception) {
        ProblemDetail problema =
                ProblemDetail.forStatusAndDetail(
                        HttpStatus.BAD_REQUEST, "Dados da requisição inválidos");
        problema.setProperty(
                "erros",
                exception.getConstraintViolations().stream()
                        .map(
                                erro ->
                                        Map.of(
                                                "campo",
                                                erro.getPropertyPath().toString(),
                                                "mensagem",
                                                erro.getMessage()))
                        .toList());
        return problema;
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        ProblemDetail problema =
                ProblemDetail.forStatusAndDetail(status, "Dados da requisição inválidos");
        problema.setProperty(
                "erros",
                exception.getBindingResult().getFieldErrors().stream()
                        .map(
                                erro ->
                                        Map.of(
                                                "campo",
                                                erro.getField(),
                                                "mensagem",
                                                erro.getDefaultMessage() == null
                                                        ? "Valor inválido"
                                                        : erro.getDefaultMessage()))
                        .toList());
        return handleExceptionInternal(exception, problema, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        ProblemDetail problema =
                ProblemDetail.forStatusAndDetail(status, "Parâmetros da requisição inválidos");
        problema.setProperty(
                "erros",
                exception.getParameterValidationResults().stream()
                        .flatMap(
                                resultado ->
                                        resultado.getResolvableErrors().stream()
                                                .map(
                                                        erro ->
                                                                Map.of(
                                                                        "campo",
                                                                                erro
                                                                                                instanceof
                                                                                                FieldError
                                                                                                                campo
                                                                                        ? campo
                                                                                                .getField()
                                                                                        : String
                                                                                                .valueOf(
                                                                                                        resultado
                                                                                                                .getMethodParameter()
                                                                                                                .getParameterName()),
                                                                        "mensagem",
                                                                                erro
                                                                                                        .getDefaultMessage()
                                                                                                == null
                                                                                        ? "Valor"
                                                                                              + " inválido"
                                                                                        : erro
                                                                                                .getDefaultMessage())))
                        .toList());
        return handleExceptionInternal(exception, problema, headers, status, request);
    }
}
