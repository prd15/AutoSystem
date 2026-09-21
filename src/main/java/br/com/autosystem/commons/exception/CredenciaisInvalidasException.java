package br.com.autosystem.commons.exception;

// Login com e-mail inexistente ou senha errada -> HTTP 401 (mesma mensagem para os dois casos,
// para nao revelar se o e-mail existe).
public class CredenciaisInvalidasException extends RuntimeException {

    public CredenciaisInvalidasException(String mensagem) {
        super(mensagem);
    }
}
