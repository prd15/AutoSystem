package br.com.autosystem.commons.exception;

// Caso particular do 403 de regra: o registro esta fora do escopo do usuario logado (ex.: vendedor
// pedindo a venda de outro). A rota e permitida; o que barra e o dono do registro.
public class AcessoNegadoException extends PermissaoNegadaException {

    public AcessoNegadoException(String mensagem) {
        super(mensagem);
    }
}
