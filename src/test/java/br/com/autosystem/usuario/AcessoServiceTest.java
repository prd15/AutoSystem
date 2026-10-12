package br.com.autosystem.usuario;

import br.com.autosystem.commons.exception.BusinessException;
import br.com.autosystem.commons.exception.EntityNotFoundException;
import br.com.autosystem.commons.exception.PermissaoNegadaException;
import br.com.autosystem.commons.security.UsuarioPrincipal;
import br.com.autosystem.funcionario.Funcionario;
import br.com.autosystem.funcionario.FuncionarioRepository;
import br.com.autosystem.usuario.dto.AcessoAtualizacaoRequest;
import br.com.autosystem.usuario.dto.AcessoRequest;
import br.com.autosystem.usuario.dto.AcessoResponse;
import br.com.autosystem.usuario.dto.SenhaAcessoRequest;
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
import static org.mockito.Mockito.lenient;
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

    // ---- gerenciamento da conta que ja existe ----

    private Usuario conta(long id, String email, Perfil perfil) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setNome("Ana Souza");
        u.setEmail(email);
        u.setSenha("HASH-ANTIGO");
        u.setPerfil(perfil);
        u.setAtivo(true);
        u.setFuncionarioId(1L);
        return u;
    }

    private UsuarioPrincipal logado(long id, Perfil perfil) {
        Usuario u = conta(id, "logado" + id + "@x.com", perfil);
        u.setFuncionarioId(null);
        return new UsuarioPrincipal(u);
    }

    private void funcionarioComConta(Usuario conta) {
        when(funcionarioRepository.existsById(1L)).thenReturn(true);
        when(usuarioRepository.findByFuncionarioId(1L)).thenReturn(Optional.of(conta));
        lenient().when(funcionarioRepository.findById(1L)).thenReturn(Optional.of(funcionario()));
    }

    @Test
    void atualizarAcesso_funcionarioInexistente_lancaEntityNotFound() {
        when(funcionarioRepository.existsById(999L)).thenReturn(false);

        assertThatThrownBy(() -> service.atualizarAcesso(999L,
                new AcessoAtualizacaoRequest("x@x.com", Perfil.VENDEDOR, true), logado(9L, Perfil.ADMIN)))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("Funcionário não encontrado.");
    }

    @Test
    void atualizarAcesso_funcionarioSemConta_lancaEntityNotFound() {
        when(funcionarioRepository.existsById(1L)).thenReturn(true);
        when(usuarioRepository.findByFuncionarioId(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.atualizarAcesso(1L,
                new AcessoAtualizacaoRequest("x@x.com", Perfil.VENDEDOR, true), logado(9L, Perfil.ADMIN)))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("Este funcionário ainda não possui acesso ao sistema.");
    }

    @Test
    void atualizarAcesso_ok_normalizaEmail_trocaPerfil_eDesativa() {
        Usuario conta = conta(5L, "ana@x.com", Perfil.VENDEDOR);
        funcionarioComConta(conta);
        when(usuarioRepository.findByEmail("ana.souza@x.com")).thenReturn(Optional.empty());
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));

        AcessoResponse resp = service.atualizarAcesso(1L,
                new AcessoAtualizacaoRequest("  Ana.Souza@X.com ", Perfil.GERENTE, false), logado(9L, Perfil.GERENTE));

        assertThat(resp.email()).isEqualTo("ana.souza@x.com");
        assertThat(resp.perfil()).isEqualTo(Perfil.GERENTE);
        assertThat(resp.ativo()).isFalse();
        assertThat(conta.getSenha()).isEqualTo("HASH-ANTIGO");   // editar a conta nao mexe na senha
        verify(usuarioRepository).save(conta);
    }

    @Test
    void atualizarAcesso_mantendoOProprioEmail_naoAcusaDuplicidade() {
        Usuario conta = conta(5L, "ana@x.com", Perfil.VENDEDOR);
        funcionarioComConta(conta);
        when(usuarioRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(conta));
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));

        AcessoResponse resp = service.atualizarAcesso(1L,
                new AcessoAtualizacaoRequest("ana@x.com", Perfil.VENDEDOR, false), logado(9L, Perfil.ADMIN));

        assertThat(resp.ativo()).isFalse();
    }

    @Test
    void atualizarAcesso_emailDeOutraConta_lancaBusinessComCampoEmail() {
        funcionarioComConta(conta(5L, "ana@x.com", Perfil.VENDEDOR));
        when(usuarioRepository.findByEmail("bia@x.com")).thenReturn(Optional.of(conta(6L, "bia@x.com", Perfil.VENDEDOR)));

        BusinessException ex = catchThrowableOfType(() -> service.atualizarAcesso(1L,
                new AcessoAtualizacaoRequest("bia@x.com", Perfil.VENDEDOR, true), logado(9L, Perfil.ADMIN)),
                BusinessException.class);

        assertThat(ex.getCampos()).containsEntry("email", "Este e-mail já está sendo utilizado por outro usuário.");
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void atualizarAcesso_gerenteEmContaDeAdministrador_lancaPermissaoNegada() {
        funcionarioComConta(conta(5L, "chefe@x.com", Perfil.ADMIN));

        assertThatThrownBy(() -> service.atualizarAcesso(1L,
                new AcessoAtualizacaoRequest("chefe@x.com", Perfil.VENDEDOR, false), logado(9L, Perfil.GERENTE)))
                .isInstanceOf(PermissaoNegadaException.class)
                .hasMessage("Somente administradores podem gerenciar contas com perfil de Administrador.");
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void atualizarAcesso_gerenteAtribuindoAdministrador_lancaPermissaoNegada() {
        funcionarioComConta(conta(5L, "ana@x.com", Perfil.VENDEDOR));

        assertThatThrownBy(() -> service.atualizarAcesso(1L,
                new AcessoAtualizacaoRequest("ana@x.com", Perfil.ADMIN, true), logado(9L, Perfil.GERENTE)))
                .isInstanceOf(PermissaoNegadaException.class)
                .hasMessage("Somente administradores podem atribuir o perfil de Administrador.");
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void atualizarAcesso_adminPromoveAAdministrador_ok() {
        Usuario conta = conta(5L, "ana@x.com", Perfil.GERENTE);
        funcionarioComConta(conta);
        when(usuarioRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(conta));
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));

        AcessoResponse resp = service.atualizarAcesso(1L,
                new AcessoAtualizacaoRequest("ana@x.com", Perfil.ADMIN, true), logado(9L, Perfil.ADMIN));

        assertThat(resp.perfil()).isEqualTo(Perfil.ADMIN);
    }

    @Test
    void atualizarAcesso_propriaConta_naoDesativa() {
        funcionarioComConta(conta(5L, "ana@x.com", Perfil.GERENTE));

        BusinessException ex = catchThrowableOfType(() -> service.atualizarAcesso(1L,
                new AcessoAtualizacaoRequest("ana@x.com", Perfil.GERENTE, false), logado(5L, Perfil.GERENTE)),
                BusinessException.class);

        assertThat(ex.getCampos()).containsEntry("ativo", "Você não pode desativar o próprio acesso.");
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void atualizarAcesso_propriaConta_naoTrocaOProprioPerfil() {
        funcionarioComConta(conta(5L, "ana@x.com", Perfil.GERENTE));

        BusinessException ex = catchThrowableOfType(() -> service.atualizarAcesso(1L,
                new AcessoAtualizacaoRequest("ana@x.com", Perfil.VENDEDOR, true), logado(5L, Perfil.GERENTE)),
                BusinessException.class);

        assertThat(ex.getCampos()).containsEntry("perfil", "Você não pode alterar o próprio perfil.");
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void atualizarAcesso_propriaConta_podeTrocarOEmail() {
        Usuario conta = conta(5L, "ana@x.com", Perfil.GERENTE);
        funcionarioComConta(conta);
        when(usuarioRepository.findByEmail("ana.nova@x.com")).thenReturn(Optional.empty());
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));

        AcessoResponse resp = service.atualizarAcesso(1L,
                new AcessoAtualizacaoRequest("ana.nova@x.com", Perfil.GERENTE, true), logado(5L, Perfil.GERENTE));

        assertThat(resp.email()).isEqualTo("ana.nova@x.com");
    }

    @Test
    void redefinirSenha_ok_gravaOHashDaSenhaNova() {
        Usuario conta = conta(5L, "ana@x.com", Perfil.VENDEDOR);
        funcionarioComConta(conta);
        when(passwordEncoder.encode("nova-senha")).thenReturn("HASH-NOVO");

        service.redefinirSenha(1L, new SenhaAcessoRequest("nova-senha"), logado(9L, Perfil.GERENTE));

        assertThat(conta.getSenha()).isEqualTo("HASH-NOVO");     // BCrypt, nunca texto puro
        verify(usuarioRepository).save(conta);
    }

    @Test
    void redefinirSenha_funcionarioSemConta_lancaEntityNotFound() {
        when(funcionarioRepository.existsById(1L)).thenReturn(true);
        when(usuarioRepository.findByFuncionarioId(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.redefinirSenha(1L, new SenhaAcessoRequest("nova-senha"), logado(9L, Perfil.ADMIN)))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("Este funcionário ainda não possui acesso ao sistema.");
    }

    @Test
    void redefinirSenha_gerenteEmContaDeAdministrador_lancaPermissaoNegada() {
        funcionarioComConta(conta(5L, "chefe@x.com", Perfil.ADMIN));

        assertThatThrownBy(() -> service.redefinirSenha(1L, new SenhaAcessoRequest("nova-senha"), logado(9L, Perfil.GERENTE)))
                .isInstanceOf(PermissaoNegadaException.class);
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void redefinirSenha_daPropriaConta_lancaBusiness() {
        funcionarioComConta(conta(5L, "ana@x.com", Perfil.GERENTE));

        assertThatThrownBy(() -> service.redefinirSenha(1L, new SenhaAcessoRequest("nova-senha"), logado(5L, Perfil.GERENTE)))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Para trocar a própria senha, use a opção de alterar senha da sua conta.");
        verify(usuarioRepository, never()).save(any());
    }
}
