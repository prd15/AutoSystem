package br.com.autosystem.usuario;

import br.com.autosystem.commons.exception.BusinessException;
import br.com.autosystem.commons.exception.EntityNotFoundException;
import br.com.autosystem.commons.exception.PermissaoNegadaException;
import br.com.autosystem.commons.security.UsuarioPrincipal;
import br.com.autosystem.funcionario.Funcionario;
import br.com.autosystem.funcionario.FuncionarioRepository;
import br.com.autosystem.funcionario.StatusFuncionario;
import br.com.autosystem.usuario.dto.AcessoAtualizacaoRequest;
import br.com.autosystem.usuario.dto.AcessoRequest;
import br.com.autosystem.usuario.dto.AcessoResponse;
import br.com.autosystem.usuario.dto.SenhaAcessoRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

// Conta de login (usuario) de um funcionario: criacao (card B2) e gerenciamento da conta que ja
// existe (e-mail, perfil, situacao e senha). Fica no pacote usuario porque o que se grava aqui e um
// Usuario; as rotas, por coesao, moram em FuncionarioController.
@Service
public class AcessoService {

    private final UsuarioRepository usuarioRepository;
    private final FuncionarioRepository funcionarioRepository;
    private final PasswordEncoder passwordEncoder;

    public AcessoService(UsuarioRepository usuarioRepository,
                         FuncionarioRepository funcionarioRepository,
                         PasswordEncoder passwordEncoder) {
        this.usuarioRepository = usuarioRepository;
        this.funcionarioRepository = funcionarioRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public AcessoResponse criarAcesso(Long funcionarioId, AcessoRequest req, UsuarioPrincipal principal) {
        if (req.perfil() == Perfil.ADMIN
                && (principal == null || principal.getPerfil() != Perfil.ADMIN)) {
            throw new PermissaoNegadaException(
                    "Somente administradores podem criar contas com perfil de Administrador.");
        }

        Funcionario funcionario = funcionarioRepository.findById(funcionarioId)
                .orElseThrow(() -> new EntityNotFoundException("Funcionário não encontrado."));
        boolean ativo = req.ativo() != null ? req.ativo() : Boolean.TRUE;
        exigirFuncionarioAtivoParaAtivar(funcionario, ativo);

        usuarioRepository.findByFuncionarioId(funcionarioId).ifPresent(u -> {
            throw new BusinessException("Este funcionário já possui acesso ao sistema.");
        });

        String email = req.email().toLowerCase(Locale.ROOT).trim();
        usuarioRepository.findByEmail(email).ifPresent(u -> {
            String msg = "Este e-mail já está sendo utilizado por outro usuário.";
            throw new BusinessException(msg, "email", msg);
        });
        exigirEmailLivreDeCadastro(email, funcionarioId);

        Usuario usuario = new Usuario();
        usuario.setNome(funcionario.getNome());               // nome da conta = nome do funcionario
        usuario.setEmail(email);
        usuario.setSenha(passwordEncoder.encode(req.senha())); // BCrypt — nunca texto puro
        usuario.setPerfil(req.perfil() != null ? req.perfil() : Perfil.VENDEDOR);
        usuario.setAtivo(ativo);
        usuario.setFuncionarioId(funcionarioId);

        return AcessoResponse.from(usuarioRepository.save(usuario));
    }

    // PUT /api/funcionarios/{id}/acesso. Desativar ou trocar o perfil vale na hora para quem esta
    // logado com a conta (RevalidacaoDeSessaoFilter confere a sessao a cada requisicao).
    @Transactional
    public AcessoResponse atualizarAcesso(Long funcionarioId, AcessoAtualizacaoRequest req, UsuarioPrincipal principal) {
        Usuario usuario = contaDoFuncionario(funcionarioId);
        exigirPermissaoSobre(usuario, principal);
        exigirFuncionarioAtivoParaAtivar(funcionarioRepository.findById(funcionarioId).orElseThrow(), req.ativo());
        if (req.perfil() == Perfil.ADMIN && !ehAdmin(principal)) {
            throw new PermissaoNegadaException(
                    "Somente administradores podem atribuir o perfil de Administrador.");
        }
        // Ninguem se tranca para fora nem muda o proprio nivel: isso depende de outra pessoa.
        if (ehAPropriaConta(usuario, principal)) {
            if (!req.ativo()) {
                String msg = "Você não pode desativar o próprio acesso.";
                throw new BusinessException(msg, "ativo", msg);
            }
            if (req.perfil() != usuario.getPerfil()) {
                String msg = "Você não pode alterar o próprio perfil.";
                throw new BusinessException(msg, "perfil", msg);
            }
        }

        String email = req.email().toLowerCase(Locale.ROOT).trim();
        usuarioRepository.findByEmail(email)
                .filter(outro -> !outro.getId().equals(usuario.getId()))
                .ifPresent(outro -> {
                    String msg = "Este e-mail já está sendo utilizado por outro usuário.";
                    throw new BusinessException(msg, "email", msg);
                });
        exigirEmailLivreDeCadastro(email, funcionarioId);

        usuario.setEmail(email);
        usuario.setPerfil(req.perfil());
        usuario.setAtivo(req.ativo());
        return AcessoResponse.from(usuarioRepository.save(usuario));
    }

    // PUT /api/funcionarios/{id}/acesso/senha. As sessoes abertas com a senha antiga caem na proxima
    // requisicao. A propria senha se troca em PUT /api/auth/senha, que confere a senha atual.
    @Transactional
    public void redefinirSenha(Long funcionarioId, SenhaAcessoRequest req, UsuarioPrincipal principal) {
        Usuario usuario = contaDoFuncionario(funcionarioId);
        exigirPermissaoSobre(usuario, principal);
        if (ehAPropriaConta(usuario, principal)) {
            throw new BusinessException("Para trocar a própria senha, use a opção de alterar senha da sua conta.");
        }
        usuario.setSenha(passwordEncoder.encode(req.novaSenha())); // BCrypt — nunca texto puro
        usuarioRepository.save(usuario);
    }

    // O acesso nao fica ativo para funcionario inativo (FUN-04): reative o funcionario primeiro.
    private static void exigirFuncionarioAtivoParaAtivar(Funcionario funcionario, boolean ativo) {
        if (ativo && funcionario.getStatus() == StatusFuncionario.INATIVO) {
            String msg = "Este funcionário está inativo. Reative o funcionário antes de ativar o acesso.";
            throw new BusinessException(msg, "ativo", msg);
        }
    }

    // O e-mail de acesso nao pode ser o e-mail cadastral de outro funcionario (FUN-03).
    private void exigirEmailLivreDeCadastro(String email, Long funcionarioId) {
        if (funcionarioRepository.existsByEmailAndIdNot(email, funcionarioId)) {
            String msg = "Este e-mail é o e-mail cadastral de outro funcionário.";
            throw new BusinessException(msg, "email", msg);
        }
    }

    private Usuario contaDoFuncionario(Long funcionarioId) {
        if (!funcionarioRepository.existsById(funcionarioId)) {
            throw new EntityNotFoundException("Funcionário não encontrado.");
        }
        return usuarioRepository.findByFuncionarioId(funcionarioId)
                .orElseThrow(() -> new EntityNotFoundException("Este funcionário ainda não possui acesso ao sistema."));
    }

    // Conta de administrador so e gerenciada por administrador (o gerente nao a edita, nao a
    // desativa nem redefine a senha dela).
    private void exigirPermissaoSobre(Usuario usuario, UsuarioPrincipal principal) {
        if (usuario.getPerfil() == Perfil.ADMIN && !ehAdmin(principal)) {
            throw new PermissaoNegadaException(
                    "Somente administradores podem gerenciar contas com perfil de Administrador.");
        }
    }

    private static boolean ehAdmin(UsuarioPrincipal principal) {
        return principal != null && principal.getPerfil() == Perfil.ADMIN;
    }

    private static boolean ehAPropriaConta(Usuario usuario, UsuarioPrincipal principal) {
        return principal != null && usuario.getId().equals(principal.getId());
    }
}
