package br.com.autosystem.funcionario;

import br.com.autosystem.commons.exception.BusinessException;
import br.com.autosystem.commons.exception.EntityNotFoundException;
import br.com.autosystem.funcionario.dto.FuncionarioRequest;
import br.com.autosystem.funcionario.dto.FuncionarioResponse;
import br.com.autosystem.funcionario.dto.VendedorAtivoResponse;
import br.com.autosystem.usuario.Usuario;
import br.com.autosystem.usuario.UsuarioRepository;
import br.com.autosystem.usuario.dto.AcessoResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class FuncionarioService {

    private final FuncionarioRepository repository;
    private final UsuarioRepository usuarioRepository;

    public FuncionarioService(FuncionarioRepository repository, UsuarioRepository usuarioRepository) {
        this.repository = repository;
        this.usuarioRepository = usuarioRepository;
    }

    @Transactional(readOnly = true)
    public List<FuncionarioResponse> listar() {
        List<Funcionario> funcionarios = repository.findAllByOrderByNomeAsc();

        // Carrega as contas de login vinculadas de uma vez (sem N+1) e indexa por funcionario.
        // TODO(card B3): quando houver login, mascarar o e-mail de contas admin para quem nao
        // for admin (acesso = {perfil: admin, email: null, ativo}).
        List<Long> ids = funcionarios.stream().map(Funcionario::getId).toList();
        Map<Long, AcessoResponse> acessos = ids.isEmpty() ? Map.of()
                : usuarioRepository.findByFuncionarioIdIn(ids).stream()
                        .collect(Collectors.toMap(Usuario::getFuncionarioId, AcessoResponse::from));

        return funcionarios.stream()
                .map(f -> FuncionarioResponse.from(f, acessos.get(f.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<VendedorAtivoResponse> vendedoresAtivos() {
        return repository.findByCargoAndStatusOrderByNomeAsc(Cargo.VENDEDOR, StatusFuncionario.ATIVO).stream()
                .map(VendedorAtivoResponse::from)
                .toList();
    }

    @Transactional
    public FuncionarioResponse criar(FuncionarioRequest req) {
        String cpf = soDigitos(req.cpf());
        validarCpfDisponivel(cpf, null, "Já existe um funcionário cadastrado com este CPF.");

        Funcionario funcionario = new Funcionario();
        aplicar(req, funcionario, cpf);
        return FuncionarioResponse.from(repository.save(funcionario));
    }

    @Transactional
    public FuncionarioResponse atualizar(Long id, FuncionarioRequest req) {
        Funcionario funcionario = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Funcionário não encontrado."));
        String cpf = soDigitos(req.cpf());
        validarCpfDisponivel(cpf, id, "Já existe outro funcionário cadastrado com este CPF.");

        aplicar(req, funcionario, cpf);
        Funcionario salvo = repository.save(funcionario);
        // Ao editar, o funcionario pode ja ter conta de login; devolve o 'acesso' atual (ou null).
        AcessoResponse acesso = usuarioRepository.findByFuncionarioId(salvo.getId())
                .map(AcessoResponse::from)
                .orElse(null);
        return FuncionarioResponse.from(salvo, acesso);
    }

    private void aplicar(FuncionarioRequest req, Funcionario funcionario, String cpf) {
        funcionario.setNome(req.nome().trim());
        funcionario.setCpf(cpf);
        funcionario.setTelefone(req.telefone().trim());
        funcionario.setEmail(normalizarEmail(req.email()));
        funcionario.setCargo(req.cargo());
        funcionario.setStatus(req.status() == null ? StatusFuncionario.ATIVO : req.status());
        funcionario.setDataAdmissao(req.dataAdmissao());
        // Regra do front (store.criarFuncionario): comissao so vale para vendedor; nos demais e 0.
        funcionario.setComissao(comissaoDe(req));
    }

    private BigDecimal comissaoDe(FuncionarioRequest req) {
        if (req.cargo() != Cargo.VENDEDOR || req.comissao() == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return req.comissao().setScale(2, RoundingMode.HALF_UP);
    }

    private void validarCpfDisponivel(String cpf, Long idAtual, String mensagem) {
        repository.findByCpf(cpf)
                .filter(existente -> idAtual == null || !existente.getId().equals(idAtual))
                .ifPresent(existente -> {
                    throw new BusinessException(mensagem, "cpf", mensagem);
                });
    }

    private String soDigitos(String valor) {
        return valor == null ? null : valor.replaceAll("\\D", "");
    }

    private String normalizarEmail(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        return email.trim().toLowerCase();
    }
}
