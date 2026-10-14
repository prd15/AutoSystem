package br.com.autosystem.funcionario;

import br.com.autosystem.commons.exception.ValidacaoException;

import java.util.List;

// Resolve o vendedor entre os vendedores ATIVOS, pelo vendedor_id ou pelo nome. Pelo nome precisa
// casar com exatamente um (nome que nao casa ou que casa com homonimos e recusado com 422 no campo
// "vendedor"); com homonimos, so o vendedor_id resolve. E a mesma regra do registro de venda, de
// financiamentos e de consorcios.
public final class VendedorAtivo {

    static final String ID_SEM_CANDIDATO = "Selecione um vendedor ativo cadastrado.";
    static final String HOMONIMOS =
            "Há mais de um vendedor ativo com este nome. Escolha o vendedor na lista (vendedor_id).";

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
            throw new ValidacaoException("vendedor", HOMONIMOS);
        }
        return candidatos.get(0);
    }

    // vendedor_id quando vier (identifica a pessoa, inclusive entre homonimos); senao, o nome
    // (semCandidato e a mensagem quando o nome nao casa). O id precisa ser de um vendedor ATIVO:
    // inativo ou de outro cargo e recusado como inexistente.
    public static Funcionario porIdOuNome(List<Funcionario> vendedoresAtivos, Long id, String nome, String semCandidato) {
        if (id != null) {
            return vendedoresAtivos.stream()
                    .filter(f -> f.getId().equals(id))
                    .findFirst()
                    .orElseThrow(() -> new ValidacaoException("vendedor_id", ID_SEM_CANDIDATO));
        }
        return porNome(vendedoresAtivos, nome.trim(), semCandidato);
    }
}
