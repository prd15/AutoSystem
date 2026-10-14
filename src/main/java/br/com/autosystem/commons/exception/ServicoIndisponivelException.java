package br.com.autosystem.commons.exception;

// Falha de infraestrutura (banco fora do ar, conexao recusada) -> HTTP 503. A mensagem e para o
// usuario; a causa tecnica vai so para o log.
public class ServicoIndisponivelException extends RuntimeException {

    public ServicoIndisponivelException(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }
}
