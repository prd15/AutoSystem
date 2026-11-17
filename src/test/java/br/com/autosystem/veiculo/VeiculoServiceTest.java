package br.com.autosystem.veiculo;

import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.commons.exception.BusinessException;
import br.com.autosystem.commons.exception.EntityNotFoundException;
import br.com.autosystem.commons.exception.ValidacaoException;
import br.com.autosystem.reserva.Reserva;
import br.com.autosystem.reserva.ReservaService;
import br.com.autosystem.veiculo.dto.VeiculoRequest;
import br.com.autosystem.veiculo.dto.VeiculoResponse;
import br.com.autosystem.venda.Venda;
import br.com.autosystem.venda.VendaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VeiculoServiceTest {

    @Mock
    VeiculoRepository repository;
    @Mock
    VendaRepository vendaRepository;
    @Mock
    ReservaService reservaService;

    VeiculoService service;

    @BeforeEach
    void init() {
        Clock clock = Clock.fixed(Instant.parse("2026-09-16T12:00:00Z"), ZoneOffset.UTC);
        service = new VeiculoService(repository, vendaRepository, reservaService, clock);
    }

    private VeiculoRequest req(String placa) {
        return new VeiculoRequest("Honda", "Civic EXL", 2021, "Prata", 1000,
                new BigDecimal("100000.00"), placa, null, null, null, null);
    }

    private VeiculoRequest reqStatus(StatusVeiculo status, String placa) {
        return new VeiculoRequest("Honda", "Civic EXL", 2021, "Prata", 1000,
                new BigDecimal("100000.00"), placa, status, null, null, null);
    }

    private Veiculo veiculo(String marca, String modelo, StatusVeiculo status) {
        Veiculo v = new Veiculo();
        v.setMarca(marca);
        v.setModelo(modelo);
        v.setAno(2021);
        v.setCor("Prata");
        v.setQuilometragem(1000);
        v.setPreco(new BigDecimal("100000.00"));
        v.setStatus(status);
        return v;
    }

    @Test
    void criar_normalizaPlacaParaMaiusculo_eDefineDisponivelPorPadrao() {
        when(repository.findByPlaca("ABC1D23")).thenReturn(Optional.empty());
        when(repository.save(any(Veiculo.class))).thenAnswer(inv -> inv.getArgument(0));

        service.criar(req("abc1d23"));

        ArgumentCaptor<Veiculo> captor = ArgumentCaptor.forClass(Veiculo.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getPlaca()).isEqualTo("ABC1D23");
        assertThat(captor.getValue().getStatus()).isEqualTo(StatusVeiculo.DISPONIVEL);
    }

    @Test
    void criar_arredondaPrecoParaDuasCasas() {
        when(repository.save(any(Veiculo.class))).thenAnswer(inv -> inv.getArgument(0));

        var req = new VeiculoRequest("Honda", "Civic", 2021, "Prata", 1000,
                new BigDecimal("100000.5"), "", null, null, null, null);
        service.criar(req);

        ArgumentCaptor<Veiculo> captor = ArgumentCaptor.forClass(Veiculo.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getPreco()).isEqualByComparingTo("100000.50");
        assertThat(captor.getValue().getPreco().scale()).isEqualTo(2);
    }

    @Test
    void criar_comPlacaDuplicada_lancaBusinessException_comCampoPlaca_eNaoSalva() {
        when(repository.findByPlaca("ABC1D23")).thenReturn(Optional.of(new Veiculo()));

        BusinessException ex = catchThrowableOfType(() -> service.criar(req("ABC1D23")), BusinessException.class);
        assertThat(ex).hasMessageContaining("Já existe um veículo cadastrado com esta placa");
        assertThat(ex.getCampos()).containsEntry("placa", "Já existe um veículo cadastrado com esta placa.");
        verify(repository, never()).save(any());
    }

    @Test
    void criar_comAnoForaDoIntervalo_lancaValidacao_comCampoAno_eNaoSalva() {
        var req = new VeiculoRequest("Honda", "Civic", 1800, "Prata", 1000,
                new BigDecimal("100000.00"), "ABC1D23", null, null, null, null);

        ValidacaoException ex = catchThrowableOfType(() -> service.criar(req), ValidacaoException.class);
        assertThat(ex.getCampos()).containsEntry("ano", "O ano deve estar entre 1950 e o ano seguinte.");
        verify(repository, never()).save(any());
    }

    @Test
    void criar_comStatusVendido_lancaValidacao_comCampoStatus_eNaoSalva() {
        ValidacaoException ex = catchThrowableOfType(
                () -> service.criar(reqStatus(StatusVeiculo.VENDIDO, "")), ValidacaoException.class);

        assertThat(ex.getCampos()).containsEntry("status", "Um veículo não pode ser cadastrado como vendido.");
        verify(repository, never()).save(any());
    }

    @Test
    void atualizar_veiculoComVenda_paraStatusNaoVendido_lancaBusiness_eNaoSalva() {
        when(repository.travarPorId(1L)).thenReturn(Optional.of(veiculo("Honda", "Civic", StatusVeiculo.VENDIDO)));
        when(vendaRepository.findByVeiculoId(1L)).thenReturn(Optional.of(new Venda()));

        assertThatThrownBy(() -> service.atualizar(1L, reqStatus(StatusVeiculo.DISPONIVEL, "")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("não pode voltar ao estoque");

        verify(repository, never()).save(any());
    }

    @Test
    void atualizar_veiculoComVenda_mantendoVendido_ehPermitido() {
        when(repository.travarPorId(1L)).thenReturn(Optional.of(veiculo("Honda", "Civic", StatusVeiculo.VENDIDO)));
        when(vendaRepository.findByVeiculoId(1L)).thenReturn(Optional.of(new Venda()));
        when(repository.save(any(Veiculo.class))).thenAnswer(inv -> inv.getArgument(0));

        service.atualizar(1L, reqStatus(StatusVeiculo.VENDIDO, ""));

        verify(repository).save(any(Veiculo.class));
    }

    @Test
    void atualizar_veiculoSemVenda_paraVendido_lancaValidacao_comCampoStatus_eNaoSalva() {
        Veiculo disponivel = veiculo("Honda", "Civic", StatusVeiculo.DISPONIVEL);
        when(repository.travarPorId(1L)).thenReturn(Optional.of(disponivel));
        when(vendaRepository.findByVeiculoId(1L)).thenReturn(Optional.empty());

        ValidacaoException ex = catchThrowableOfType(
                () -> service.atualizar(1L, reqStatus(StatusVeiculo.VENDIDO, "")), ValidacaoException.class);

        assertThat(ex.getCampos())
                .containsEntry("status", "Um veículo só pode ficar vendido pelo registro de uma venda.");
        assertThat(disponivel.getStatus()).isEqualTo(StatusVeiculo.DISPONIVEL);
        verify(repository, never()).save(any());
    }

    @Test
    void listarVendaveis_consultaStatusDiferenteDeVendido_eMapeiaParaResponse() {
        when(repository.findByStatusNotOrderByMarcaAscModeloAsc(StatusVeiculo.VENDIDO))
                .thenReturn(List.of(
                        veiculo("Honda", "Civic", StatusVeiculo.DISPONIVEL),
                        veiculo("Toyota", "Corolla", StatusVeiculo.RESERVADO)));

        List<VeiculoResponse> vendaveis = service.listarVendaveis();

        assertThat(vendaveis).extracting(VeiculoResponse::marca).containsExactly("Honda", "Toyota");
        assertThat(vendaveis).extracting(VeiculoResponse::status)
                .doesNotContain(StatusVeiculo.VENDIDO);
    }

    @Test
    void excluir_inexistente_lancaEntityNotFound() {
        when(repository.travarPorId(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.excluir(99L)).isInstanceOf(EntityNotFoundException.class);
        verify(repository, never()).deleteById(any());
    }

    @Test
    void excluir_semVendaRegistrada_removeOVeiculo() {
        when(repository.travarPorId(1L)).thenReturn(Optional.of(veiculo("Honda", "Civic", StatusVeiculo.DISPONIVEL)));
        when(vendaRepository.findByVeiculoId(1L)).thenReturn(Optional.empty());

        service.excluir(1L);

        verify(repository).deleteById(1L);
    }

    @Test
    void excluir_comVendaRegistrada_lancaVeiculoComVenda_comDadosDaVenda_eNaoRemove() {
        when(repository.travarPorId(1L)).thenReturn(Optional.of(veiculo("Honda", "Civic", StatusVeiculo.DISPONIVEL)));
        when(vendaRepository.findByVeiculoId(1L)).thenReturn(Optional.of(venda()));

        assertThatThrownBy(() -> service.excluir(1L))
                .isInstanceOf(VeiculoComVendaException.class)
                .hasMessageContaining("03/09/2026")
                .extracting(ex -> ((VeiculoComVendaException) ex).getVenda())
                .satisfies(v -> {
                    assertThat(v.id()).isEqualTo(7L);
                    assertThat(v.dataVenda()).isEqualTo(LocalDate.of(2026, 9, 3));
                    assertThat(v.valorVenda()).isEqualByComparingTo("109500.00");
                    assertThat(v.cliente()).isEqualTo("Marina Alves Ribeiro");
                });

        verify(repository, never()).deleteById(any());
    }

    // Contrato de financiamento prende o veiculo (FK RESTRICT): antes, o 409 generico do banco.
    @Test
    void excluir_comFinanciamento_lancaBusiness_eNaoRemove() {
        when(repository.travarPorId(1L)).thenReturn(Optional.of(veiculo("Honda", "Civic", StatusVeiculo.DISPONIVEL)));
        when(vendaRepository.findByVeiculoId(1L)).thenReturn(Optional.empty());
        when(repository.temFinanciamento(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.excluir(1L))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Este veículo tem contrato de financiamento registrado e não pode ser excluído.");
        verify(repository, never()).deleteById(any());
    }

    // A edicao trava a linha do veiculo, como a venda: uma nao grava por cima da outra.
    @Test
    void atualizar_travaALinhaDoVeiculo_naoUsaOFindByIdSemTrava() {
        when(repository.travarPorId(1L)).thenReturn(Optional.of(veiculo("Honda", "Civic", StatusVeiculo.DISPONIVEL)));
        when(vendaRepository.findByVeiculoId(1L)).thenReturn(Optional.empty());
        when(repository.save(any(Veiculo.class))).thenAnswer(inv -> inv.getArgument(0));

        service.atualizar(1L, reqStatus(StatusVeiculo.DISPONIVEL, ""));

        verify(repository).travarPorId(1L);
        verify(repository, never()).findById(any());
    }

    // Card da reserva: "reservado" nao se poe a mao (como o "vendido"), nem no cadastro nem na edicao.
    @Test
    void criar_comoReservado_lancaValidacaoNoStatus() {
        assertThatThrownBy(() -> service.criar(reqStatus(StatusVeiculo.RESERVADO, "")))
                .isInstanceOfSatisfying(ValidacaoException.class, e -> assertThat(e.getCampos())
                        .containsEntry("status", "Um veículo só pode ficar reservado pelo registro de uma reserva."));
        verify(repository, never()).save(any());
    }

    @Test
    void atualizar_disponivelParaReservado_lancaValidacao_eNaoSalva() {
        when(repository.travarPorId(1L)).thenReturn(Optional.of(veiculo("Honda", "Civic", StatusVeiculo.DISPONIVEL)));
        when(vendaRepository.findByVeiculoId(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.atualizar(1L, reqStatus(StatusVeiculo.RESERVADO, "")))
                .isInstanceOf(ValidacaoException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void atualizar_tirandoDoReservadoComReservaAtiva_lancaBusinessException() {
        Veiculo reservado = veiculo("Honda", "Civic", StatusVeiculo.RESERVADO);
        when(repository.travarPorId(1L)).thenReturn(Optional.of(reservado));
        when(vendaRepository.findByVeiculoId(1L)).thenReturn(Optional.empty());
        when(reservaService.vigente(reservado)).thenReturn(Optional.of(new Reserva()));

        assertThatThrownBy(() -> service.atualizar(1L, reqStatus(StatusVeiculo.DISPONIVEL, "")))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Este veículo tem uma reserva ativa. Cancele a reserva antes de mudar o status.");
        verify(repository, never()).save(any());
    }

    @Test
    void excluir_comReservaAtiva_lancaBusinessException_eNaoExclui() {
        Veiculo reservado = veiculo("Honda", "Civic", StatusVeiculo.RESERVADO);
        when(repository.travarPorId(1L)).thenReturn(Optional.of(reservado));
        when(vendaRepository.findByVeiculoId(1L)).thenReturn(Optional.empty());
        when(reservaService.vigente(reservado)).thenReturn(Optional.of(new Reserva()));

        assertThatThrownBy(() -> service.excluir(1L))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Este veículo tem uma reserva ativa. Cancele a reserva antes de excluir.");
        verify(repository, never()).deleteById(any());
    }

    @Test
    void buscarPorId_inexistente_lancaEntityNotFound() {
        when(repository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.buscarPorId(99L)).isInstanceOf(EntityNotFoundException.class);
    }

    private Venda venda() {
        Cliente cliente = new Cliente();
        cliente.setNome("Marina Alves Ribeiro");

        Venda venda = new Venda();
        venda.setId(7L);
        venda.setCliente(cliente);
        venda.setValorVenda(new BigDecimal("109500.00"));
        venda.setDataVenda(LocalDate.of(2026, 9, 3));
        return venda;
    }
}
