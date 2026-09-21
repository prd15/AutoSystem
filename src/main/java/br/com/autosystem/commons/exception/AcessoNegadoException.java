package br.com.autosystem.commons.exception;

// Usuario logado tentando alcancar um registro fora do proprio escopo (ex.: vendedor pedindo
// a venda de outro). Diferente do 403 da matriz de rotas (SegurancaConfig): ali a rota inteira
// e barrada; aqui a rota e permitida e o que barra e o dono do registro.
public class AcessoNegadoException extends RuntimeException {

    public AcessoNegadoException(String mensagem) {
        super(mensagem);
    }
}
