package br.com.autosystem.funcionario;

import br.com.autosystem.commons.exception.BusinessException;
import br.com.autosystem.commons.exception.EntityNotFoundException;
import br.com.autosystem.commons.exception.ValidacaoException;
import br.com.autosystem.configuracao.ConfiguracaoService;
import br.com.autosystem.configuracao.LimitesDeTeste;
import br.com.autosystem.funcionario.dto.FuncionarioRequest;
import br.com.autosystem.funcionario.dto.FuncionarioResponse;
import br.com.autosystem.usuario.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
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
class FuncionarioServiceTest {

    @Mock
    FuncionarioRepository repository;
    @Mock
    UsuarioRepository usuarioRepository;
    @Mock
    ConfiguracaoService configuracaoService;
    @InjectMocks
    FuncionarioService service;

    @BeforeEach
    void limitesPadrao() {
        lenient().when(configuracaoService.limites()).thenReturn(LimitesDeTeste.PADRAO);
    }

    private FuncionarioRequest req(Cargo cargo, BigDecimal comissao, String cpf) {
        return new FuncionarioRequest("Patrícia Gomes", cpf, "(34) 99999-1001", "patricia@x.com",
                cargo, comissao, StatusFuncionario.ATIVO, LocalDate.of(2025, 2, 10));
    }

    @Test
    void criar_gravaCpfSoDigitos_eDevolveFuncionario() {
        when(repository.findByCpf("12345678909")).thenReturn(Optional.empty());
        when(repository.save(any(Funcionario.class))).thenAnswer(inv -> inv.getArgument(0));

        FuncionarioResponse resp = service.criar(req(Cargo.VENDEDOR, new BigDecimal("1.5"), "123.456.789-09"));

        assertThat(resp.cpf()).isEqualTo("12345678909");
        assertThat(resp.comissao()).isEqualByComparingTo("1.50");
    }

    @Test
    void criar_cargoNaoVendedor_zeraComissao() {
        when(repository.findByCpf(any())).thenReturn(Optional.empty());
        when(repository.save(any(Funcionario.class))).thenAnswer(inv -> inv.getArgument(0));

        FuncionarioResponse resp = service.criar(req(Cargo.GERENTE, new BigDecimal("5.00"), "123.456.789-09"));

        assertThat(resp.comissao()).isEqualByComparingTo("0.00");
    }

    @Test
    void criar_cpfDuplicado_lancaBusinessExceptionComCampoCpf_eNaoSalva() {
        Funcionario existente = new Funcionario();
        existente.setId(1L);
        when(repository.findByCpf("12345678909")).thenReturn(Optional.of(existente));

        BusinessException ex = catchThrowableOfType(
                () -> service.criar(req(Cargo.VENDEDOR, new BigDecimal("1.50"), "123.456.789-09")),
                BusinessException.class);

        assertThat(ex.getCampos()).containsEntry("cpf", "Já existe um funcionário cadastrado com este CPF.");
        verify(repository, never()).save(any());
    }

    @Test
    void atualizar_inexistente_lancaEntityNotFound() {
        when(repository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.atualizar(999L, req(Cargo.VENDEDOR, new BigDecimal("1.50"), "123.456.789-09")))
                .isInstanceOf(EntityNotFoundException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void atualizar_mantemProprioCpf_naoConflita() {
        Funcionario atual = new Funcionario();
        atual.setId(7L);
        atual.setCpf("12345678909");
        when(repository.findById(7L)).thenReturn(Optional.of(atual));
        when(repository.findByCpf("12345678909")).thenReturn(Optional.of(atual));
        when(repository.save(any(Funcionario.class))).thenAnswer(inv -> inv.getArgument(0));
        // Sem conta de login vinculada -> 'acesso' vem null na resposta do PUT.
        when(usuarioRepository.findByFuncionarioId(7L)).thenReturn(Optional.empty());

        FuncionarioResponse resp = service.atualizar(7L, req(Cargo.VENDEDOR, new BigDecimal("2.00"), "123.456.789-09"));

        assertThat(resp.comissao()).isEqualByComparingTo("2.00");
        verify(repository).save(any(Funcionario.class));
    }

    // ---- validacoes de cadastro sugeridas pelo QA ----

    private FuncionarioRequest reqAdmitidoEm(LocalDate admissao) {
        return new FuncionarioRequest("Patrícia Gomes", "123.456.789-09", "(34) 99999-1001", "patricia@x.com",
                Cargo.VENDEDOR, new BigDecimal("1.50"), StatusFuncionario.ATIVO, admissao);
    }

    @Test
    void criar_cpfComDigitoVerificadorErrado_lancaValidacaoNoCampoCpf_eNaoSalva() {
        ValidacaoException ex = catchThrowableOfType(
                () -> service.criar(req(Cargo.VENDEDOR, new BigDecimal("1.50"), "123.456.789-10")),
                ValidacaoException.class);

        assertThat(ex.getCampos()).containsEntry("cpf", "CPF inválido");
        verify(repository, never()).save(any());
    }

    @Test
    void criar_cpfDeUmDigitoSo_lancaValidacaoNoCampoCpf() {
        ValidacaoException ex = catchThrowableOfType(
                () -> service.criar(req(Cargo.VENDEDOR, new BigDecimal("1.50"), "111.111.111-11")),
                ValidacaoException.class);

        assertThat(ex.getCampos()).containsEntry("cpf", "CPF inválido");
    }

    // Cadastro anterior a regra, com CPF invalido gravado: editar ou inativar reenvia o mesmo CPF e
    // precisa continuar funcionando.
    @Test
    void atualizar_mantendoOCpfInvalidoQueJaEstavaGravado_passa() {
        Funcionario antigo = new Funcionario();
        antigo.setId(7L);
        antigo.setCpf("12345678910");
        when(repository.findById(7L)).thenReturn(Optional.of(antigo));
        when(repository.findByCpf("12345678910")).thenReturn(Optional.of(antigo));
        when(repository.save(any(Funcionario.class))).thenAnswer(inv -> inv.getArgument(0));
        when(usuarioRepository.findByFuncionarioId(7L)).thenReturn(Optional.empty());

        FuncionarioResponse resp = service.atualizar(7L, req(Cargo.VENDEDOR, new BigDecimal("2.00"), "123.456.789-10"));

        assertThat(resp.cpf()).isEqualTo("12345678910");
        verify(repository).save(any(Funcionario.class));
    }

    @Test
    void atualizar_trocandoParaCpfInvalido_lancaValidacaoNoCampoCpf_eNaoSalva() {
        Funcionario atual = new Funcionario();
        atual.setId(7L);
        atual.setCpf("12345678909");
        when(repository.findById(7L)).thenReturn(Optional.of(atual));

        ValidacaoException ex = catchThrowableOfType(
                () -> service.atualizar(7L, req(Cargo.VENDEDOR, new BigDecimal("2.00"), "123.456.789-10")),
                ValidacaoException.class);

        assertThat(ex.getCampos()).containsEntry("cpf", "CPF inválido");
        verify(repository, never()).save(any());
    }

    @Test
    void criar_dataDeAdmissaoAntesDe1950_lancaValidacaoNoCampoDataAdmissao() {
        when(repository.findByCpf(any())).thenReturn(Optional.empty());

        ValidacaoException ex = catchThrowableOfType(
                () -> service.criar(reqAdmitidoEm(LocalDate.of(202, 10, 1))), ValidacaoException.class);

        assertThat(ex.getCampos()).containsEntry("data_admissao", "A data de admissão deve ser a partir de 01/01/1950.");
        verify(repository, never()).save(any());
    }

    @Test
    void criar_dataDeAdmissaoEm1950_passa() {
        when(repository.findByCpf(any())).thenReturn(Optional.empty());
        when(repository.save(any(Funcionario.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThat(service.criar(reqAdmitidoEm(LocalDate.of(1950, 1, 1))).dataAdmissao())
                .isEqualTo(LocalDate.of(1950, 1, 1));
    }

    // ---- comissao padrao das Configuracoes ----

    private FuncionarioRequest vendedorSemComissao() {
        return new FuncionarioRequest("Patrícia Gomes", "123.456.789-09", "(34) 99999-1001", "patricia@x.com",
                Cargo.VENDEDOR, null, StatusFuncionario.ATIVO, LocalDate.of(2025, 2, 10));
    }

    @Test
    void criar_vendedorSemComissao_nasceComAComissaoPadraoDasConfiguracoes() {
        when(repository.findByCpf(any())).thenReturn(Optional.empty());
        when(repository.save(any(Funcionario.class))).thenAnswer(inv -> inv.getArgument(0));
        when(configuracaoService.comissaoPadrao()).thenReturn(new BigDecimal("1.5"));

        assertThat(service.criar(vendedorSemComissao()).comissao()).isEqualByComparingTo("1.50");
    }

    @Test
    void atualizar_vendedorSemComissao_mantemAComissaoQueJaTinha() {
        Funcionario atual = new Funcionario();
        atual.setId(7L);
        atual.setCpf("12345678909");
        atual.setCargo(Cargo.VENDEDOR);
        atual.setComissao(new BigDecimal("2.50"));
        when(repository.findById(7L)).thenReturn(Optional.of(atual));
        when(repository.findByCpf("12345678909")).thenReturn(Optional.of(atual));
        when(repository.save(any(Funcionario.class))).thenAnswer(inv -> inv.getArgument(0));
        when(usuarioRepository.findByFuncionarioId(7L)).thenReturn(Optional.empty());

        assertThat(service.atualizar(7L, vendedorSemComissao()).comissao()).isEqualByComparingTo("2.50");
        verify(configuracaoService, never()).comissaoPadrao();
    }

    @Test
    void atualizar_quemPassaASerVendedorSemComissao_recebeAPadrao() {
        Funcionario atual = new Funcionario();
        atual.setId(7L);
        atual.setCpf("12345678909");
        atual.setCargo(Cargo.FINANCEIRO);
        atual.setComissao(BigDecimal.ZERO);
        when(repository.findById(7L)).thenReturn(Optional.of(atual));
        when(repository.findByCpf("12345678909")).thenReturn(Optional.of(atual));
        when(repository.save(any(Funcionario.class))).thenAnswer(inv -> inv.getArgument(0));
        when(usuarioRepository.findByFuncionarioId(7L)).thenReturn(Optional.empty());
        when(configuracaoService.comissaoPadrao()).thenReturn(new BigDecimal("1.50"));

        assertThat(service.atualizar(7L, vendedorSemComissao()).comissao()).isEqualByComparingTo("1.50");
    }
}
