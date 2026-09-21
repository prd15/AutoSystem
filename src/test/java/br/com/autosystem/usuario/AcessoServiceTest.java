package br.com.autosystem.usuario;

import br.com.autosystem.commons.exception.BusinessException;
import br.com.autosystem.commons.exception.EntityNotFoundException;
import br.com.autosystem.funcionario.Funcionario;
import br.com.autosystem.funcionario.FuncionarioRepository;
import br.com.autosystem.usuario.dto.AcessoRequest;
import br.com.autosystem.usuario.dto.AcessoResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AcessoServiceTest {

    @Mock
    UsuarioRepository usuarioRepository;
    @Mock
    FuncionarioRepository funcionarioRepository;
    @Mock
    org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;
    @InjectMocks
    AcessoService service;

    private Funcionario funcionario() {
        Funcionario f = new Funcionario();
        f.setId(1L);
        f.setNome("Ana Souza");
        return f;
    }

    private AcessoRequest req(String email, Perfil perfil) {
        return new AcessoRequest(email, "123456", perfil, null);
    }

    @Test
    void criarAcesso_funcionarioInexistente_lancaEntityNotFound() {
        when(funcionarioRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.criarAcesso(999L, req("x@x.com", Perfil.VENDEDOR), null))
                .isInstanceOf(EntityNotFoundException.class);
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void criarAcesso_funcionarioJaComAcesso_lancaBusiness() {
        when(funcionarioRepository.findById(1L)).thenReturn(Optional.of(funcionario()));
        when(usuarioRepository.findByFuncionarioId(1L)).thenReturn(Optional.of(new Usuario()));

        assertThatThrownBy(() -> service.criarAcesso(1L, req("ana@x.com", Perfil.VENDEDOR), null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("já possui acesso");
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void criarAcesso_emailEmUso_lancaBusinessComCampoEmail() {
        when(funcionarioRepository.findById(1L)).thenReturn(Optional.of(funcionario()));
        when(usuarioRepository.findByFuncionarioId(1L)).thenReturn(Optional.empty());
        when(usuarioRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(new Usuario()));

        BusinessException ex = catchThrowableOfType(
                () -> service.criarAcesso(1L, req("ANA@x.com", Perfil.VENDEDOR), null), BusinessException.class);

        assertThat(ex.getCampos()).containsEntry("email", "Este e-mail já está sendo utilizado por outro usuário.");
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void criarAcesso_ok_usaNomeDoFuncionario_hashDaSenha_ePerfilPadrao() {
        when(funcionarioRepository.findById(1L)).thenReturn(Optional.of(funcionario()));
        when(usuarioRepository.findByFuncionarioId(1L)).thenReturn(Optional.empty());
        when(usuarioRepository.findByEmail(any())).thenReturn(Optional.empty());
        when(passwordEncoder.encode("123456")).thenReturn("HASH");
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));

        // perfil ausente -> padrao VENDEDOR; e-mail normalizado para minusculo.
        AcessoResponse resp = service.criarAcesso(1L, req("Ana@AutoSystem.com.BR", null), null);

        ArgumentCaptor<Usuario> captor = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepository).save(captor.capture());
        Usuario salvo = captor.getValue();
        assertThat(salvo.getNome()).isEqualTo("Ana Souza");            // nome = nome do funcionario
        assertThat(salvo.getEmail()).isEqualTo("ana@autosystem.com.br");
        assertThat(salvo.getSenha()).isEqualTo("HASH");                // BCrypt, nunca texto puro
        assertThat(salvo.getPerfil()).isEqualTo(Perfil.VENDEDOR);
        assertThat(salvo.getAtivo()).isTrue();
        assertThat(salvo.getFuncionarioId()).isEqualTo(1L);
        assertThat(resp.email()).isEqualTo("ana@autosystem.com.br");
    }
}
