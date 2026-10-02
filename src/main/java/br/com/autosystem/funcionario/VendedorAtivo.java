package br.com.autosystem.funcionario;

import br.com.autosystem.commons.exception.ValidacaoException;

import java.util.List;

// Resolve o vendedor pelo nome entre os vendedores ATIVOS: precisa casar com exatamente um (nome que
// nao casa ou que casa com homonimos e recusado com 422 no campo "vendedor"). E a mesma regra do
// registro de venda, de financiamentos e de consorcios, que recebem o vendedor pelo nome.
public final class VendedorAtivo {

    private VendedorAtivo() {
    }

    public static Funcionario porNome(List<Funcionario> vendedoresAtivos, String nome) {
        return porNome(vendedoresAtivos, nome, "Nenhum vendedor ativo com este nome.");
    }

    // semCandidato: mensagem quando nenhum vendedor ativo casa (a venda usa a do front,
    // "Selecione um vendedor ativo cadastrado.").
    public static Funcionario porNome(List<Funcionario> vendedoresAtivos, String nome, String semCandidato) {
        List<Funcionario> candidatos = vendedoresAtivos.stream()
                .filter(f -> nome.equalsIgnoreCase(f.getNome()))
                .toList();
        if (candidatos.isEmpty()) {
            throw new ValidacaoException("vendedor", semCandidato);
        }
        if (candidatos.size() > 1) {
            throw new ValidacaoException("vendedor",
                    "Há mais de um vendedor ativo com este nome. Selecione pelo identificador.");
        }
        return candidatos.get(0);
    }
}
