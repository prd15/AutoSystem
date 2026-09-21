package br.com.autosystem.commons.exception;

// Login de conta desativada -> HTTP 403 (credenciais corretas, mas o acesso esta bloqueado).
public class UsuarioInativoException extends RuntimeException {

    public UsuarioInativoException(String mensagem) {
        super(mensagem);
    }
}
