package br.com.autosystem.funcionario;

import br.com.autosystem.commons.exception.BusinessException;
import br.com.autosystem.commons.exception.EntityNotFoundException;
import br.com.autosystem.funcionario.dto.FuncionarioRequest;
import br.com.autosystem.funcionario.dto.FuncionarioResponse;
import br.com.autosystem.usuario.UsuarioRepository;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FuncionarioServiceTest {

    @Mock
    FuncionarioRepository repository;
    @Mock
    UsuarioRepository usuarioRepository;
    @InjectMocks
    FuncionarioService service;

    private FuncionarioRequest req(Cargo cargo, BigDecimal comissao, String cpf) {
        return new FuncionarioRequest("Patrícia Gomes", cpf, "(34) 99999-1001", "patricia@x.com",
                cargo, comissao, StatusFuncionario.ATIVO, LocalDate.of(2025, 2, 10));
    }

    @Test
    void criar_gravaCpfSoDigitos_eDevolveFuncionario() {
        when(repository.findByCpf("12345678910")).thenReturn(Optional.empty());
        when(repository.save(any(Funcionario.class))).thenAnswer(inv -> inv.getArgument(0));

        FuncionarioResponse resp = service.criar(req(Cargo.VENDEDOR, new BigDecimal("1.5"), "123.456.789-10"));

        assertThat(resp.cpf()).isEqualTo("12345678910");
        assertThat(resp.comissao()).isEqualByComparingTo("1.50");
    }

    @Test
    void criar_cargoNaoVendedor_zeraComissao() {
        when(repository.findByCpf(any())).thenReturn(Optional.empty());
        when(repository.save(any(Funcionario.class))).thenAnswer(inv -> inv.getArgument(0));

        FuncionarioResponse resp = service.criar(req(Cargo.GERENTE, new BigDecimal("5.00"), "123.456.789-10"));

        assertThat(resp.comissao()).isEqualByComparingTo("0.00");
    }

    @Test
    void criar_cpfDuplicado_lancaBusinessExceptionComCampoCpf_eNaoSalva() {
        Funcionario existente = new Funcionario();
        existente.setId(1L);
        when(repository.findByCpf("12345678910")).thenReturn(Optional.of(existente));

        BusinessException ex = catchThrowableOfType(
                () -> service.criar(req(Cargo.VENDEDOR, new BigDecimal("1.50"), "123.456.789-10")),
                BusinessException.class);

        assertThat(ex.getCampos()).containsEntry("cpf", "Já existe um funcionário cadastrado com este CPF.");
        verify(repository, never()).save(any());
    }

    @Test
    void atualizar_inexistente_lancaEntityNotFound() {
        when(repository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.atualizar(999L, req(Cargo.VENDEDOR, new BigDecimal("1.50"), "123.456.789-10")))
                .isInstanceOf(EntityNotFoundException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void atualizar_mantemProprioCpf_naoConflita() {
        Funcionario atual = new Funcionario();
        atual.setId(7L);
        atual.setCpf("12345678910");
        when(repository.findById(7L)).thenReturn(Optional.of(atual));
        when(repository.findByCpf("12345678910")).thenReturn(Optional.of(atual));
        when(repository.save(any(Funcionario.class))).thenAnswer(inv -> inv.getArgument(0));
        // Sem conta de login vinculada -> 'acesso' vem null na resposta do PUT.
        when(usuarioRepository.findByFuncionarioId(7L)).thenReturn(Optional.empty());

        FuncionarioResponse resp = service.atualizar(7L, req(Cargo.VENDEDOR, new BigDecimal("2.00"), "123.456.789-10"));

        assertThat(resp.comissao()).isEqualByComparingTo("2.00");
        verify(repository).save(any(Funcionario.class));
    }
}
