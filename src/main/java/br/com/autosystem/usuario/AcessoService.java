package br.com.autosystem.usuario;

import br.com.autosystem.commons.exception.BusinessException;
import br.com.autosystem.commons.exception.EntityNotFoundException;
import br.com.autosystem.commons.exception.PermissaoNegadaException;
import br.com.autosystem.commons.security.UsuarioPrincipal;
import br.com.autosystem.funcionario.Funcionario;
import br.com.autosystem.funcionario.FuncionarioRepository;
import br.com.autosystem.usuario.dto.AcessoRequest;
import br.com.autosystem.usuario.dto.AcessoResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Cria a conta de login (usuario) de um funcionario (card B2). Fica no pacote usuario porque o
// que nasce aqui e um Usuario; a rota, por coesao, mora em FuncionarioController.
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

        usuarioRepository.findByFuncionarioId(funcionarioId).ifPresent(u -> {
            throw new BusinessException("Este funcionário já possui acesso ao sistema.");
        });

        String email = req.email().toLowerCase().trim();
        usuarioRepository.findByEmail(email).ifPresent(u -> {
            String msg = "Este e-mail já está sendo utilizado por outro usuário.";
            throw new BusinessException(msg, "email", msg);
        });

        Usuario usuario = new Usuario();
        usuario.setNome(funcionario.getNome());               // nome da conta = nome do funcionario
        usuario.setEmail(email);
        usuario.setSenha(passwordEncoder.encode(req.senha())); // BCrypt — nunca texto puro
        usuario.setPerfil(req.perfil() != null ? req.perfil() : Perfil.VENDEDOR);
        usuario.setAtivo(req.ativo() != null ? req.ativo() : Boolean.TRUE);
        usuario.setFuncionarioId(funcionarioId);

        return AcessoResponse.from(usuarioRepository.save(usuario));
    }
}
