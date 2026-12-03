package br.com.autosystem.funcionario;

import br.com.autosystem.commons.Cpf;
import br.com.autosystem.commons.exception.BusinessException;
import br.com.autosystem.commons.exception.EntityNotFoundException;
import br.com.autosystem.commons.exception.PermissaoNegadaException;
import br.com.autosystem.commons.security.UsuarioPrincipal;
import br.com.autosystem.commons.exception.ValidacaoException;
import br.com.autosystem.configuracao.ConfiguracaoService;
import br.com.autosystem.funcionario.dto.FuncionarioRequest;
import br.com.autosystem.funcionario.dto.FuncionarioResponse;
import br.com.autosystem.funcionario.dto.VendedorAtivoResponse;
import br.com.autosystem.usuario.Perfil;
import br.com.autosystem.usuario.Usuario;
import br.com.autosystem.usuario.UsuarioRepository;
import br.com.autosystem.usuario.dto.AcessoResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class FuncionarioService {

    // Protege de erro de digitacao no ano (0202, 1025): ninguem em atividade foi admitido antes disso.
    private static final LocalDate ADMISSAO_MINIMA = LocalDate.of(1950, 1, 1);

    private final FuncionarioRepository repository;
    private final UsuarioRepository usuarioRepository;
    private final ConfiguracaoService configuracaoService;

    public FuncionarioService(FuncionarioRepository repository, UsuarioRepository usuarioRepository,
                              ConfiguracaoService configuracaoService) {
        this.repository = repository;
        this.usuarioRepository = usuarioRepository;
        this.configuracaoService = configuracaoService;
    }

    @Transactional(readOnly = true)
    public List<FuncionarioResponse> listar() {
        return listar(null);
    }

    // Conta de administrador e "conta administrativa protegida" para quem nao e admin: o e-mail de
    // login vem nulo (perfil e situacao continuam), como a tela ja espera.
    @Transactional(readOnly = true)
    public List<FuncionarioResponse> listar(UsuarioPrincipal principal) {
        List<Funcionario> funcionarios = repository.findAllByOrderByNomeAsc();
        boolean veContasAdmin = ehAdmin(principal);

        // Carrega as contas de login vinculadas de uma vez (sem N+1) e indexa por funcionario.
        List<Long> ids = funcionarios.stream().map(Funcionario::getId).toList();
        Map<Long, AcessoResponse> acessos = ids.isEmpty() ? Map.of()
                : usuarioRepository.findByFuncionarioIdIn(ids).stream()
                        .collect(Collectors.toMap(Usuario::getFuncionarioId,
                                conta -> veContasAdmin || conta.getPerfil() != Perfil.ADMIN
                                        ? AcessoResponse.from(conta)
                                        : AcessoResponse.protegida(conta)));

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
        exigirCpfValido(cpf);
        validarCpfDisponivel(cpf, null, "Já existe um funcionário cadastrado com este CPF.");
        validarEmailLivreDeAcesso(normalizarEmail(req.email()), null);

        Funcionario funcionario = new Funcionario();
        aplicar(req, funcionario, cpf);
        return FuncionarioResponse.from(repository.save(funcionario));
    }

    public FuncionarioResponse atualizar(Long id, FuncionarioRequest req) {
        return atualizar(id, req, null);
    }

    // principal: quem edita (null = chamada interna, sem as regras sobre a propria conta).
    @Transactional
    public FuncionarioResponse atualizar(Long id, FuncionarioRequest req, UsuarioPrincipal principal) {
        Funcionario funcionario = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Funcionário não encontrado."));
        String cpf = soDigitos(req.cpf());
        // So confere o digito quando o CPF muda: cadastro anterior a esta regra, com CPF invalido,
        // continua podendo ser editado e inativado (a tela reenvia o CPF que ja estava gravado).
        if (!cpf.equals(funcionario.getCpf())) {
            exigirCpfValido(cpf);
        }
        validarCpfDisponivel(cpf, id, "Já existe outro funcionário cadastrado com este CPF.");
        validarEmailLivreDeAcesso(normalizarEmail(req.email()), id);

        Usuario conta = usuarioRepository.findByFuncionarioId(id).orElse(null);
        // O cadastro de quem tem conta de administrador so e alterado por administrador (a tela ja
        // esconde "Editar" e "Inativar" para o gerente; aqui a regra vale para a API toda).
        if (conta != null && conta.getPerfil() == Perfil.ADMIN && !ehAdmin(principal)) {
            throw new PermissaoNegadaException(
                    "Somente administradores podem alterar o cadastro de funcionários com acesso de Administrador.");
        }
        aplicar(req, funcionario, cpf);
        // Inativar o funcionario bloqueia o login dele (FUN-04). Reativar NAO reativa o acesso: quem
        // decide e quem gerencia o acesso (docs/adr/0002-usuarios-funcionarios-e-perfis.md).
        if (funcionario.getStatus() == StatusFuncionario.INATIVO && conta != null && Boolean.TRUE.equals(conta.getAtivo())) {
            bloquearAcesso(conta, principal);
        }
        Funcionario salvo = repository.save(funcionario);
        // Ao editar, o funcionario pode ja ter conta de login; devolve o 'acesso' atual (ou null).
        AcessoResponse acesso = conta == null ? null : AcessoResponse.from(conta);
        return FuncionarioResponse.from(salvo, acesso);
    }

    // Sem principal (chamada interna ou teste de contrato sem o filtro de seguranca) vale como admin,
    // como no restante do modulo; pela API o principal sempre vem.
    private static boolean ehAdmin(UsuarioPrincipal principal) {
        return principal == null || principal.getPerfil() == Perfil.ADMIN;
    }

    private void bloquearAcesso(Usuario conta, UsuarioPrincipal principal) {
        if (principal != null) {
            if (conta.getId().equals(principal.getId())) {
                String msg = "Você não pode inativar o próprio funcionário: isso bloquearia o seu acesso.";
                throw new BusinessException(msg, "status", msg);
            }
            if (conta.getPerfil() == Perfil.ADMIN && principal.getPerfil() != Perfil.ADMIN) {
                throw new PermissaoNegadaException(
                        "Somente administradores podem inativar funcionários com acesso de Administrador.");
            }
        }
        conta.setAtivo(false);
        usuarioRepository.save(conta);
    }

    // O e-mail cadastral nao pode ser o e-mail de acesso (login) de outra pessoa (FUN-03).
    private void validarEmailLivreDeAcesso(String email, Long funcionarioId) {
        if (email == null) {
            return;
        }
        usuarioRepository.findByEmail(email)
                .filter(conta -> funcionarioId == null || !funcionarioId.equals(conta.getFuncionarioId()))
                .ifPresent(conta -> {
                    String msg = "Este e-mail já é o acesso de outra pessoa.";
                    throw new BusinessException(msg, "email", msg);
                });
    }

    private void aplicar(FuncionarioRequest req, Funcionario funcionario, String cpf) {
        if (req.dataAdmissao().isBefore(ADMISSAO_MINIMA)) {
            throw new ValidacaoException("data_admissao", "A data de admissão deve ser a partir de 01/01/1950.");
        }
        // Antes de mexer no cargo: a comissao de quem ja era vendedor depende do cadastro anterior.
        BigDecimal comissao = comissaoDe(req, funcionario);
        funcionario.setNome(req.nome().trim());
        funcionario.setCpf(cpf);
        funcionario.setTelefone(req.telefone().trim());
        funcionario.setEmail(normalizarEmail(req.email()));
        funcionario.setCargo(req.cargo());
        funcionario.setStatus(req.status() == null ? StatusFuncionario.ATIVO : req.status());
        funcionario.setDataAdmissao(req.dataAdmissao());
        exigirComissaoDentroDoTeto(comissao, funcionario.getComissao());
        funcionario.setComissao(comissao);
    }

    // Teto vindo das Configuracoes (inicial 10%). Na edicao, a comissao que ja estava gravada continua
    // aceita mesmo que o admin tenha baixado o teto depois: o cadastro nao fica preso (como no CPF).
    private void exigirComissaoDentroDoTeto(BigDecimal nova, BigDecimal atual) {
        BigDecimal teto = configuracaoService.limites().comissaoMaxima();
        boolean inalterada = atual != null && nova.compareTo(atual) == 0;
        if (nova.compareTo(teto) > 0 && !inalterada) {
            throw new ValidacaoException("comissao", "A comissão não pode passar de "
                    + teto.setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',') + "%.");
        }
    }

    // Regra do front (store.criarFuncionario): comissao so vale para vendedor; nos demais e 0.
    // Vendedor sem comissao informada: quem ja era vendedor mantem a sua; quem passa a ser vendedor
    // agora nasce com a comissao padrao das Configuracoes (antes nascia com 0%).
    private BigDecimal comissaoDe(FuncionarioRequest req, Funcionario atual) {
        if (req.cargo() != Cargo.VENDEDOR) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        if (req.comissao() != null) {
            return req.comissao().setScale(2, RoundingMode.HALF_UP);
        }
        if (atual.getCargo() == Cargo.VENDEDOR && atual.getComissao() != null) {
            return atual.getComissao();
        }
        return configuracaoService.comissaoPadrao().setScale(2, RoundingMode.HALF_UP);
    }

    private void exigirCpfValido(String cpf) {
        if (!Cpf.valido(cpf)) {
            throw new ValidacaoException("cpf", "CPF inválido");
        }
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
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
