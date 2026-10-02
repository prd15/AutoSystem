package br.com.autosystem.commons.security;

import br.com.autosystem.funcionario.FuncionarioRepository;
import br.com.autosystem.usuario.Perfil;
import org.springframework.stereotype.Component;

// Resolve o escopo de dados do usuario logado nas telas de vendas/indicadores.
// - admin/gerente (ou sem login, ex.: testes de contrato): vê a loja inteira;
// - vendedor: o id do proprio funcionario -> filtra so as vendas dele;
// - vendedor sem funcionario vinculado: nao vê venda nenhuma.
@Component
public class EscopoVendedor {

    private final FuncionarioRepository funcionarioRepository;

    public EscopoVendedor(FuncionarioRepository funcionarioRepository) {
        this.funcionarioRepository = funcionarioRepository;
    }

    // Escopo sempre por ID: comparar nome deixaria homonimos compartilharem escopo e faria um
    // funcionario renomeado perder as proprias vendas.
    public EscopoVendas escopo(UsuarioPrincipal principal) {
        if (principal == null || principal.getPerfil() != Perfil.VENDEDOR) {
            return EscopoVendas.todas();
        }
        Long funcionarioId = principal.getFuncionarioId();
        if (funcionarioId == null) {
            return EscopoVendas.semVinculo();
        }
        // Vinculo apontando para funcionario inexistente vale tanto quanto vinculo nenhum.
        return funcionarioRepository.findById(funcionarioId)
                .map(f -> EscopoVendas.vinculado(f.getId(), f.getNome()))
                .orElseGet(EscopoVendas::semVinculo);
    }
}
