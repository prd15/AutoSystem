package br.com.autosystem.commons.exception;

// Usuario logado barrado por uma regra do service (ex.: gerente alterando a conta de um admin)
// -> HTTP 403 no GlobalExceptionHandler. Diferente do 403 da matriz de rotas (SegurancaConfig):
// ali a rota inteira e barrada; aqui a rota e permitida e quem barra e a regra.
public class PermissaoNegadaException extends RuntimeException {

    public PermissaoNegadaException(String message) {
        super(message);
    }
}
