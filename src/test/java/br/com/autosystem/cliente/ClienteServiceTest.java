package br.com.autosystem.cliente;

import br.com.autosystem.cliente.dto.ClienteRequest;
import br.com.autosystem.commons.exception.BusinessException;
import br.com.autosystem.commons.exception.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// Unitario: cobre validacao (CPF) e mapeamento de entrada. A listagem/busca por id agregam
// com SQL (JdbcClient) e sao cobertas em ClienteServiceIntegrationTest (Postgres real).
@ExtendWith(MockitoExtension.class)
class ClienteServiceTest {

    @Mock
    ClienteRepository repository;
    @Mock
    JdbcClient jdbcClient;

    @InjectMocks
    ClienteService service;

    @Test
    void cadastrar_removeMascaraDoCpf_eNormalizaEmail() {
        when(repository.findByCpf("52998224725")).thenReturn(Optional.empty());
        when(repository.save(any(Cliente.class))).thenAnswer(inv -> inv.getArgument(0));

        service.cadastrar(new ClienteRequest("Ana Souza", "529.982.247-25", "(34) 99999-0001", "ANA@Exemplo.com"));

        ArgumentCaptor<Cliente> captor = ArgumentCaptor.forClass(Cliente.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getCpf()).isEqualTo("52998224725");
        assertThat(captor.getValue().getEmail()).isEqualTo("ana@exemplo.com");
    }

    @Test
    void cadastrar_comCpfDuplicado_lancaBusinessException_comCampoCpf_eNaoSalva() {
        when(repository.findByCpf("52998224725")).thenReturn(Optional.of(new Cliente()));

        BusinessException ex = catchThrowableOfType(() -> service.cadastrar(
                new ClienteRequest("Ana", "529.982.247-25", "(34) 99999-0001", "ana@x.com")),
                BusinessException.class);

        assertThat(ex).hasMessageContaining("Já existe um cliente com este CPF");
        assertThat(ex.getCampos()).containsEntry("cpf", "Já existe um cliente com este CPF.");
        verify(repository, never()).save(any());
    }

    // buscarPorId e o caminho feliz de atualizar agregam via SQL (JdbcClient) -> cobertos em
    // ClienteServiceIntegrationTest (Postgres real).

    @Test
    void atualizar_inexistente_lancaEntityNotFound_eNaoSalva() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.atualizar(99L,
                new ClienteRequest("Ana", "529.982.247-25", "(34) 90000-0000", "ana@x.com")))
                .isInstanceOf(EntityNotFoundException.class);

        verify(repository, never()).save(any());
    }

    @Test
    void atualizar_comCpfDeOutroCliente_lancaBusinessException_eNaoSalva() {
        when(repository.findById(1L)).thenReturn(Optional.of(cliente(1L, "Ana", "52998224725")));
        when(repository.findByCpf("52998224725")).thenReturn(Optional.of(cliente(2L, "Bruno", "52998224725")));

        assertThatThrownBy(() -> service.atualizar(1L,
                new ClienteRequest("Ana", "529.982.247-25", "(34) 90000-0000", "ana@x.com")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Já existe um cliente com este CPF");

        verify(repository, never()).save(any());
    }

    private Cliente cliente(Long id, String nome, String cpf) {
        Cliente c = new Cliente();
        c.setId(id);
        c.setNome(nome);
        c.setCpf(cpf);
        c.setTelefone("34999990000");
        return c;
    }
}
