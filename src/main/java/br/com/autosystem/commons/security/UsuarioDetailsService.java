package br.com.autosystem.commons.security;

import br.com.autosystem.usuario.UsuarioRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.Locale;

// Carrega o usuario por e-mail (sem diferenciar maiusculas) para o provedor do login. Nao e bean:
// quem o cria e o AutenticacaoConfig, que monta o provedor com ele (um UserDetailsService solto no
// contexto faria o Spring avisar que ha duas formas de login configuradas).
// Usuario inexistente vira, por padrao, BadCredentialsException -> 401 (mesma msg de senha errada).
public class UsuarioDetailsService implements UserDetailsService {

    private final UsuarioRepository usuarioRepository;

    public UsuarioDetailsService(UsuarioRepository usuarioRepository) {
        this.usuarioRepository = usuarioRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        return usuarioRepository.findByEmail(email.trim().toLowerCase(Locale.ROOT))
                .map(UsuarioPrincipal::new)
                .orElseThrow(() -> new UsernameNotFoundException("Usuário não encontrado."));
    }
}
