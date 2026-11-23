package com.agendaSa.usuarios.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.validation.FieldError;

import java.util.List;
import java.util.Map;

@RestControllerAdvice
public class UsuarioExceptionHandler extends ResponseEntityExceptionHandler {
    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public ProblemDetail integridade() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "Operacao em conflito com os dados atuais. Atualize e tente novamente.");
    }

    @ExceptionHandler(org.springframework.orm.ObjectOptimisticLockingFailureException.class)
    public ProblemDetail concorrencia() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "Registro alterado por outra operacao. Atualize e tente novamente.");
    }

    @ExceptionHandler(com.agendaSa.integracoes.googleagenda.GoogleFalha.class)
    public ProblemDetail google(com.agendaSa.integracoes.googleagenda.GoogleFalha falha) {
        var p = ProblemDetail.forStatusAndDetail(falha.permanente() ? HttpStatus.CONFLICT : HttpStatus.SERVICE_UNAVAILABLE,
                "Nao foi possivel concluir a operacao do Google Agenda.");
        p.setProperty("code", falha.codigo());
        return p;
    }
    @ExceptionHandler(com.agendaSa.shared.crypto.DadosProtegidosException.class)
    public ProblemDetail dadosProtegidos() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "Nao foi possivel acessar os dados protegidos.");
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(org.springframework.http.converter.HttpMessageNotReadableException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return handleExceptionInternal(ex, ProblemDetail.forStatusAndDetail(status, "Corpo da requisicao invalido ou campo nao permitido."), headers, status, request);
    }

    @ExceptionHandler(UsuarioNaoEncontradoException.class)
    public ProblemDetail naoEncontrado(UsuarioNaoEncontradoException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler(EmailDuplicadoException.class)
    public ProblemDetail emailDuplicado(EmailDuplicadoException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException exception,
            HttpHeaders headers, HttpStatusCode status,
            WebRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, "Dados do usuário inválidos");
        List<Map<String, String>> erros = exception.getBindingResult().getFieldErrors().stream()
                .map(erro -> Map.of("campo", erro.getField(), "mensagem",
                        erro.getDefaultMessage() == null ? "Valor inválido" : erro.getDefaultMessage()))
                .toList();
        problem.setProperty("erros", erros);
        return handleExceptionInternal(exception, problem, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException exception,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, "Parâmetros da requisição inválidos");
        List<Map<String, String>> erros = exception.getParameterValidationResults().stream()
                .flatMap(resultado -> resultado.getResolvableErrors().stream().map(erro -> Map.of(
                        "campo", erro instanceof FieldError campo ? campo.getField()
                                : String.valueOf(resultado.getMethodParameter().getParameterName()),
                        "mensagem", erro.getDefaultMessage() == null ? "Valor inválido" : erro.getDefaultMessage())))
                .toList();
        problem.setProperty("erros", erros);
        return handleExceptionInternal(exception, problem, headers, status, request);
    }
}
