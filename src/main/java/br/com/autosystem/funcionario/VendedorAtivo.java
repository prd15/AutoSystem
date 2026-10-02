package br.com.autosystem.funcionario;

import br.com.autosystem.commons.exception.ValidacaoException;

import java.util.List;

// Resolve o vendedor pelo nome entre os vendedores ATIVOS: precisa casar com exatamente um (nome que
// nao casa ou que casa com homonimos e recusado com 422 no campo "vendedor"). E a mesma regra do
// registro de venda (VendaService.idDoVendedorAtivo), aqui reutilizavel por financiamentos e
// consorcios, que tambem recebem o vendedor pelo nome.
public final class VendedorAtivo {

    private VendedorAtivo() {
    }

    public static Funcionario porNome(List<Funcionario> vendedoresAtivos, String nome) {
        List<Funcionario> candidatos = vendedoresAtivos.stream()
                .filter(f -> nome.equalsIgnoreCase(f.getNome()))
                .toList();
        if (candidatos.isEmpty()) {
            throw new ValidacaoException("vendedor", "Nenhum vendedor ativo com este nome.");
        }
        if (candidatos.size() > 1) {
            throw new ValidacaoException("vendedor",
                    "Há mais de um vendedor ativo com este nome. Selecione pelo identificador.");
        }
        return candidatos.get(0);
    }
}
