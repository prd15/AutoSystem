package br.com.autosystem.commons.security;

// Escopo de vendas do usuario logado, resolvido por ID e nunca por nome: dois funcionarios
// homonimos sao pessoas diferentes, e renomear um funcionario nao pode mudar o que ele enxerga.
//
// Tres estados possiveis:
//   - irrestrito            -> admin/gerente (ou sem login, ex.: testes de contrato): ve tudo;
//   - vinculado(id, nome)   -> vendedor com funcionario: so as vendas daquele funcionario;
//   - semVinculo            -> vendedor sem funcionario valido: nao ve nada e nao registra venda.
public record EscopoVendas(boolean irrestrito, Long funcionarioId, String nomeFuncionario) {

    private static final EscopoVendas IRRESTRITO = new EscopoVendas(true, null, null);
    private static final EscopoVendas SEM_VINCULO = new EscopoVendas(false, null, null);

    public static EscopoVendas todas() {
        return IRRESTRITO;
    }

    public static EscopoVendas semVinculo() {
        return SEM_VINCULO;
    }

    public static EscopoVendas vinculado(Long funcionarioId, String nomeFuncionario) {
        return new EscopoVendas(false, funcionarioId, nomeFuncionario);
    }

    public boolean semVinculoDefinido() {
        return !irrestrito && funcionarioId == null;
    }

    // Venda sem vendedor_id nao pertence a ninguem: invisivel para vendedor, visivel para admin.
    public boolean alcanca(Long vendedorIdDaVenda) {
        if (irrestrito) {
            return true;
        }
        return funcionarioId != null && funcionarioId.equals(vendedorIdDaVenda);
    }
}
