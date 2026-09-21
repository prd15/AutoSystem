package br.com.autosystem.commons.handler;

import br.com.autosystem.commons.exception.AcessoNegadoException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

// Advice separado so para o 403 de escopo. Fica ANTES do GlobalExceptionHandler porque aquele
// tem um catch-all de Exception, que senao transformaria este caso em 500.
// TODO: juntar ao GlobalExceptionHandler quando o card que mexe nele for mergeado.
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class AcessoNegadoHandler {

    @ExceptionHandler(AcessoNegadoException.class)
    public ProblemDetail handleAcessoNegado(AcessoNegadoException ex) {
        ProblemDetail pd = ProblemDetail.forStatus(HttpStatus.FORBIDDEN);
        pd.setTitle("Acesso negado");
        pd.setProperty("erro", ex.getMessage());
        return pd;
    }
}
