package br.com.autosystem.commons;

import br.com.autosystem.IntegracaoTest;
import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.cliente.ClienteRepository;
import br.com.autosystem.commons.security.UsuarioPrincipal;
import br.com.autosystem.usuario.Perfil;
import br.com.autosystem.usuario.Usuario;
import br.com.autosystem.usuario.UsuarioRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;

// Auditoria de autoria (@CreatedBy/@LastModifiedBy): com usuario logado, criado_por = id dele;
// sem sessao, fica nulo.
class AuditoriaIntegrationTest extends IntegracaoTest {

    @Autowired
    ClienteRepository clienteRepository;
    @Autowired
    UsuarioRepository usuarioRepository;

    @AfterEach
    void limparContexto() {
        SecurityContextHolder.clearContext();
    }

    private Cliente novoCliente(String cpf) {
        Cliente c = new Cliente();
        c.setNome("Cliente X");
        c.setCpf(cpf);
        c.setTelefone("34999990000");
        return c;
    }

    private void autenticar(Usuario usuario) {
        UsuarioPrincipal principal = new UsuarioPrincipal(usuario);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    @Test
    void comUsuarioLogado_gravaCriadoPor() {
        Usuario admin = new Usuario();
        admin.setNome("Admin");
        admin.setEmail("admin@autosystem.com.br");
        admin.setSenha("$2a$10$abcdefghijklmnopqrstuv");
        admin.setPerfil(Perfil.ADMIN);
        admin.setAtivo(true);
        admin = usuarioRepository.saveAndFlush(admin);

        autenticar(admin);
        Cliente salvo = clienteRepository.saveAndFlush(novoCliente("52998224725"));

        assertThat(salvo.getCriadoPor()).isEqualTo(admin.getId());
        assertThat(salvo.getAtualizadoPor()).isEqualTo(admin.getId());
    }

    @Test
    void semSessao_criadoPorFicaNulo() {
        Cliente salvo = clienteRepository.saveAndFlush(novoCliente("48211390027"));
        assertThat(salvo.getCriadoPor()).isNull();
    }
}
