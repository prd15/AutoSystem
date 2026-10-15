package br.com.autosystem.auth;

import br.com.autosystem.auth.dto.ContaRequest;
import br.com.autosystem.auth.dto.SenhaRequest;
import br.com.autosystem.auth.dto.UsuarioLogadoResponse;
import br.com.autosystem.commons.exception.BusinessException;
import br.com.autosystem.commons.exception.EntityNotFoundException;
import br.com.autosystem.commons.exception.ValidacaoException;
import br.com.autosystem.funcionario.Funcionario;
import br.com.autosystem.funcionario.FuncionarioRepository;
import br.com.autosystem.usuario.Usuario;
import br.com.autosystem.usuario.UsuarioRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class AuthService {

    private final UsuarioRepository usuarioRepository;
    private final FuncionarioRepository funcionarioRepository;
    private final PasswordEncoder passwordEncoder;

    public AuthService(UsuarioRepository usuarioRepository,
                       FuncionarioRepository funcionarioRepository,
                       PasswordEncoder passwordEncoder) {
        this.usuarioRepository = usuarioRepository;
        this.funcionarioRepository = funcionarioRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public UsuarioLogadoResponse usuarioLogado(Long usuarioId) {
        Usuario usuario = carregar(usuarioId);
        return UsuarioLogadoResponse.from(usuario, funcionarioDe(usuario));
    }

    @Transactional
    public UsuarioLogadoResponse atualizarConta(Long usuarioId, ContaRequest req) {
        Usuario usuario = carregar(usuarioId);
        String email = req.email().trim().toLowerCase(Locale.ROOT);

        usuarioRepository.findByEmail(email)
                .filter(outro -> !outro.getId().equals(usuarioId))
                .ifPresent(outro -> {
                    String msg = "Este e-mail já está sendo utilizado.";
                    throw new BusinessException(msg, "email", msg);
                });

        usuario.setNome(req.nome().trim());
        usuario.setEmail(email);
        Usuario salvo = usuarioRepository.save(usuario);
        return UsuarioLogadoResponse.from(salvo, funcionarioDe(salvo));
    }

    @Transactional
    public Usuario alterarSenha(Long usuarioId, SenhaRequest req) {
        Usuario usuario = carregar(usuarioId);

        if (!passwordEncoder.matches(req.senhaAtual(), usuario.getSenha())) {
            throw new ValidacaoException("senha_atual", "A senha atual está incorreta.");
        }
        if (req.novaSenha().equals(req.senhaAtual())) {
            throw new ValidacaoException("nova_senha", "A nova senha deve ser diferente da senha atual.");
        }

        usuario.setSenha(passwordEncoder.encode(req.novaSenha())); // BCrypt — nunca texto puro
        return usuarioRepository.save(usuario);
    }

    private Usuario carregar(Long usuarioId) {
        return usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new EntityNotFoundException("Usuário não encontrado."));
    }

    private Funcionario funcionarioDe(Usuario usuario) {
        return usuario.getFuncionarioId() == null ? null
                : funcionarioRepository.findById(usuario.getFuncionarioId()).orElse(null);
    }
}
