package br.com.autosystem.usuario;

import br.com.autosystem.commons.config.ConfiguracaoDeProducaoException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

// Administrador inicial da producao (card E2): so nasce com a tabela de usuarios vazia, a partir das
// variaveis de ambiente, e a falta delas impede a subida.
@ExtendWith(MockitoExtension.class)
class AdminInicialTest {

    @Mock
    UsuarioRepository usuarioRepository;
    @Mock
    PasswordEncoder passwordEncoder;

    private AdminInicial runner(String email, String senha) {
        return new AdminInicial(usuarioRepository, passwordEncoder, email, senha);
    }

    @Test
    void tabelaVazia_criaOAdministradorAtivo_comEmailNormalizadoESenhaEmHash() {
        when(usuarioRepository.count()).thenReturn(0L);
        when(passwordEncoder.encode("segredo-forte")).thenReturn("$2a$hash");

        runner("  Dono@Loja.com.br ", "segredo-forte").run(null);

        ArgumentCaptor<Usuario> salvo = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepository).save(salvo.capture());
        Usuario admin = salvo.getValue();
        assertThat(admin.getEmail()).isEqualTo("dono@loja.com.br");
        assertThat(admin.getSenha()).isEqualTo("$2a$hash");
        assertThat(admin.getPerfil()).isEqualTo(Perfil.ADMIN);
        assertThat(admin.getAtivo()).isTrue();
        assertThat(admin.getNome()).isEqualTo("Administrador");
        assertThat(admin.getFuncionarioId()).isNull();
    }

    // Depois que existe qualquer usuario, as variaveis sao ignoradas: nao recria nem troca senha.
    @Test
    void jaExisteUsuario_naoFazNada_mesmoComAsVariaveisInformadas() {
        when(usuarioRepository.count()).thenReturn(3L);

        runner("dono@loja.com.br", "outra-senha").run(null);

        verify(usuarioRepository, never()).save(any());
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void jaExisteUsuario_naoExigeAsVariaveis() {
        when(usuarioRepository.count()).thenReturn(1L);

        runner("", "").run(null);

        verify(usuarioRepository, never()).save(any());
    }

    @ParameterizedTest
    @CsvSource(value = {"'',segredo-forte", "dono@loja.com.br,''", "'',''", "'   ',segredo-forte"})
    void tabelaVazia_semEmailOuSenha_impedeASubida(String email, String senha) {
        when(usuarioRepository.count()).thenReturn(0L);

        assertThatThrownBy(() -> runner(email, senha).run(null))
                .isInstanceOf(ConfiguracaoDeProducaoException.class)
                .hasMessageContaining("ADMIN_EMAIL e ADMIN_SENHA");
        verify(usuarioRepository, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(ints = {5, 73})
    void senhaForaDoTamanho_impedeASubida(int tamanho) {
        when(usuarioRepository.count()).thenReturn(0L);

        assertThatThrownBy(() -> runner("dono@loja.com.br", "x".repeat(tamanho)).run(null))
                .isInstanceOf(ConfiguracaoDeProducaoException.class)
                .hasMessage("ADMIN_SENHA deve ter entre 6 e 72 caracteres (letras com acento contam como dois).");
        verify(usuarioRepository, never()).save(any());
    }

    // O teto e o do BCrypt, em bytes: 40 "ç" sao 40 caracteres, mas 80 bytes.
    @Test
    void senhaComAcentoAcimaDe72Bytes_impedeASubida() {
        when(usuarioRepository.count()).thenReturn(0L);

        assertThatThrownBy(() -> runner("dono@loja.com.br", "ç".repeat(40)).run(null))
                .isInstanceOf(ConfiguracaoDeProducaoException.class)
                .hasMessage("ADMIN_SENHA deve ter entre 6 e 72 caracteres (letras com acento contam como dois).");
        verify(usuarioRepository, never()).save(any());
    }

    // O que aparece para quem sobe a aplicacao (descricao e acao) nao pode vazar a senha informada.
    @Test
    void falhaDeConfiguracao_naoCarregaASenha() {
        when(usuarioRepository.count()).thenReturn(0L);

        ConfiguracaoDeProducaoException falha = catchThrowableOfType(ConfiguracaoDeProducaoException.class,
                () -> runner("dono@loja.com.br", "curta").run(null));

        assertThat(falha.getMessage() + falha.getAcao()).doesNotContain("curta");
        assertThat(falha.getAcao()).contains("ADMIN_EMAIL", "ADMIN_SENHA", "docs/15-operacao-em-producao.md");
    }
}
