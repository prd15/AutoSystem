package br.com.autosystem.commons.security;

import br.com.autosystem.funcionario.Funcionario;
import br.com.autosystem.funcionario.FuncionarioRepository;
import br.com.autosystem.usuario.Perfil;
import org.springframework.stereotype.Component;

// Resolve o escopo de dados do usuario logado nas telas de vendas/indicadores.
// - admin/gerente (ou sem login, ex.: testes de contrato): null -> vê a loja inteira;
// - vendedor: o nome do proprio funcionario -> filtra so as vendas dele;
// - vendedor sem funcionario vinculado: "" -> nao casa nenhuma venda (nao vê nada).
@Component
public class EscopoVendedor {

    private final FuncionarioRepository funcionarioRepository;

    public EscopoVendedor(FuncionarioRepository funcionarioRepository) {
        this.funcionarioRepository = funcionarioRepository;
    }

    public String filtro(UsuarioPrincipal principal) {
        if (principal == null || principal.getPerfil() != Perfil.VENDEDOR) {
            return null;
        }
        Long funcionarioId = principal.getFuncionarioId();
        if (funcionarioId == null) {
            return "";
        }
        return funcionarioRepository.findById(funcionarioId)
                .map(Funcionario::getNome)
                .orElse("");
    }
}
