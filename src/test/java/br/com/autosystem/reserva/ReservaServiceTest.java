package br.com.autosystem.reserva;

import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.cliente.ClienteRepository;
import br.com.autosystem.commons.Fuso;
import br.com.autosystem.commons.exception.AcessoNegadoException;
import br.com.autosystem.commons.exception.BusinessException;
import br.com.autosystem.commons.exception.ValidacaoException;
import br.com.autosystem.commons.security.EscopoVendas;
import br.com.autosystem.configuracao.ConfiguracaoService;
import br.com.autosystem.funcionario.Cargo;
import br.com.autosystem.funcionario.Funcionario;
import br.com.autosystem.funcionario.FuncionarioRepository;
import br.com.autosystem.funcionario.StatusFuncionario;
import br.com.autosystem.reserva.dto.ReservaRequest;
import br.com.autosystem.reserva.dto.ReservaResponse;
import br.com.autosystem.veiculo.StatusVeiculo;
import br.com.autosystem.veiculo.Veiculo;
import br.com.autosystem.veiculo.VeiculoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

// Regras da reserva sem banco: escopo, sinal, validade, status do veiculo e expiracao.
@ExtendWith(MockitoExtension.class)
class ReservaServiceTest {

    // 16/11/2026 em Brasilia.
    private static final LocalDate HOJE = LocalDate.of(2026, 11, 16);

    @Mock
    ReservaRepository repository;
    @Mock
    VeiculoRepository veiculoRepository;
    @Mock
    ClienteRepository clienteRepository;
    @Mock
    FuncionarioRepository funcionarioRepository;
    @Mock
    ConfiguracaoService configuracaoService;

    ReservaService service;

    private Veiculo veiculo;
    private Cliente cliente;
    private Funcionario alan;

    @BeforeEach
    void init() {
        Clock clock = Clock.fixed(Instant.parse("2026-11-16T15:00:00Z"), Fuso.PADRAO);
        service = new ReservaService(repository, veiculoRepository, clienteRepository, funcionarioRepository,
                configuracaoService, clock);
        veiculo = veiculo(StatusVeiculo.DISPONIVEL);
        cliente = new Cliente();
        cliente.setId(5L);
        cliente.setNome("Marina Alves Ribeiro");
        alan = vendedor(10L, "Alan Ferreira");
        lenient().when(configuracaoService.prazoReservaDias()).thenReturn(7);
        lenient().when(repository.save(any(Reserva.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    // ---- criar ----

    @Test
    void criar_semVinculo_negaAntesDeConsultarOVeiculo() {
        assertThatThrownBy(() -> service.criar(req("1000.00", null), EscopoVendas.semVinculo()))
                .isInstanceOf(AcessoNegadoException.class);
        verifyNoInteractions(veiculoRepository);
    }

    @Test
    void criar_vendedorLogado_reservaEmNomeProprio_ignorandoOVendedorDoCorpo() {
        prepararCriacao();
        when(funcionarioRepository.findById(10L)).thenReturn(Optional.of(alan));

        ReservaResponse r = service.criar(req("1000.00", null), EscopoVendas.vinculado(10L, "Alan Ferreira"));

        assertThat(r.vendedorId()).isEqualTo(10L);
        verify(funcionarioRepository, never()).findByCargoAndStatusOrderByNomeAsc(any(), any());
    }

    @Test
    void criar_semValidade_usaHojeMaisOPrazo_eReservaOVeiculo() {
        prepararCriacao();
        prepararVendedorDoCorpo();

        ReservaResponse r = service.criar(req("1000.00", null), EscopoVendas.todas());

        assertThat(r.validaAte()).isEqualTo(HOJE.plusDays(7));
        assertThat(r.diasRestantes()).isEqualTo(7);
        assertThat(r.status()).isEqualTo(StatusReserva.ATIVA);
        assertThat(veiculo.getStatus()).isEqualTo(StatusVeiculo.RESERVADO);
    }

    @Test
    void criar_veiculoVendido_409() {
        veiculo.setStatus(StatusVeiculo.VENDIDO);
        when(veiculoRepository.travarPorId(1L)).thenReturn(Optional.of(veiculo));

        assertThatThrownBy(() -> service.criar(req("1000.00", null), EscopoVendas.todas()))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Este veículo já foi vendido.");
    }

    @Test
    void criar_comReservaAtivaValendo_409ComAValidade() {
        when(veiculoRepository.travarPorId(1L)).thenReturn(Optional.of(veiculo));
        when(repository.findByVeiculoIdAndStatus(1L, StatusReserva.ATIVA))
                .thenReturn(Optional.of(reserva(HOJE.plusDays(2))));

        assertThatThrownBy(() -> service.criar(req("1000.00", null), EscopoVendas.todas()))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Este veículo já está reservado até 18/11/2026.");
        verify(repository, never()).save(any());
    }

    // Reservado sem reserva ativa (legado) nao recebe reserva nova: so veiculo disponivel.
    @Test
    void criar_veiculoReservadoSemReservaAtiva_409() {
        veiculo.setStatus(StatusVeiculo.RESERVADO);
        when(veiculoRepository.travarPorId(1L)).thenReturn(Optional.of(veiculo));

        assertThatThrownBy(() -> service.criar(req("1000.00", null), EscopoVendas.todas()))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Só é possível reservar um veículo disponível.");
    }

    @Test
    void criar_sinalAcimaDoPreco_422NoValorSinal() {
        prepararCriacao();
        prepararVendedorDoCorpo();

        assertThatThrownBy(() -> service.criar(req("100000.01", null), EscopoVendas.todas()))
                .isInstanceOfSatisfying(ValidacaoException.class,
                        e -> assertThat(e.getCampos()).containsKey("valor_sinal"));
    }

    @Test
    void criar_validadeAlemDoPrazo_422_comODiaNoSingular() {
        prepararCriacao();
        prepararVendedorDoCorpo();
        when(configuracaoService.prazoReservaDias()).thenReturn(1);

        assertThatThrownBy(() -> service.criar(req("1000.00", HOJE.plusDays(2)), EscopoVendas.todas()))
                .isInstanceOfSatisfying(ValidacaoException.class, e -> assertThat(e.getCampos())
                        .containsEntry("valida_ate", "A reserva pode valer no máximo 1 dia (até 17/11/2026)."));
    }

    @Test
    void criar_validadeNoPassado_422() {
        prepararCriacao();
        prepararVendedorDoCorpo();

        assertThatThrownBy(() -> service.criar(req("1000.00", HOJE.minusDays(1)), EscopoVendas.todas()))
                .isInstanceOfSatisfying(ValidacaoException.class,
                        e -> assertThat(e.getCampos()).containsKey("valida_ate"));
    }

    // ---- vigente ----

    @Test
    void vigente_ativaVencida_gravaExpirada_liberaOVeiculo_eNaoConta() {
        veiculo.setStatus(StatusVeiculo.RESERVADO);
        Reserva vencida = reserva(HOJE.minusDays(1));
        when(repository.findByVeiculoIdAndStatus(1L, StatusReserva.ATIVA)).thenReturn(Optional.of(vencida));

        assertThat(service.vigente(veiculo)).isEmpty();

        assertThat(vencida.getStatus()).isEqualTo(StatusReserva.EXPIRADA);
        assertThat(veiculo.getStatus()).isEqualTo(StatusVeiculo.DISPONIVEL);
        verify(repository).flush();
    }

    // valida_ate e inclusive: no proprio dia a reserva ainda vale.
    @Test
    void vigente_noUltimoDia_aindaVale() {
        Reserva ultimoDia = reserva(HOJE);
        when(repository.findByVeiculoIdAndStatus(1L, StatusReserva.ATIVA)).thenReturn(Optional.of(ultimoDia));

        assertThat(service.vigente(veiculo)).contains(ultimoDia);
        assertThat(ultimoDia.getStatus()).isEqualTo(StatusReserva.ATIVA);
    }

    // ---- cancelar ----

    @Test
    void cancelar_deOutroVendedor_403_eNaoMuda() {
        Reserva daBeatriz = reserva(HOJE.plusDays(3));
        daBeatriz.setVendedor(vendedor(20L, "Beatriz Ramos"));
        prepararCancelamento(daBeatriz);

        assertThatThrownBy(() -> service.cancelar(7L, null, EscopoVendas.vinculado(10L, "Alan Ferreira")))
                .isInstanceOf(AcessoNegadoException.class);
        assertThat(daBeatriz.getStatus()).isEqualTo(StatusReserva.ATIVA);
    }

    @Test
    void cancelar_convertida_409() {
        Reserva convertida = reserva(HOJE.plusDays(3));
        convertida.setStatus(StatusReserva.CONVERTIDA);
        prepararCancelamento(convertida);

        assertThatThrownBy(() -> service.cancelar(7L, null, EscopoVendas.todas()))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Esta reserva já virou venda e não pode ser cancelada.");
    }

    @Test
    void cancelar_motivoEmBranco_ficaNulo_eOVeiculoVoltaADisponivel() {
        veiculo.setStatus(StatusVeiculo.RESERVADO);
        Reserva ativa = reserva(HOJE.plusDays(3));
        prepararCancelamento(ativa);

        ReservaResponse r = service.cancelar(7L, "   ", EscopoVendas.vinculado(10L, "Alan Ferreira"));

        assertThat(r.status()).isEqualTo(StatusReserva.CANCELADA);
        assertThat(r.motivoCancelamento()).isNull();
        assertThat(r.diasRestantes()).isNull();
        assertThat(veiculo.getStatus()).isEqualTo(StatusVeiculo.DISPONIVEL);
    }

    // ---- expiracao ----

    @Test
    void expirarVencidas_travaEmOrdemMesmoComConsultaDesordenada() {
        when(repository.veiculosComReservaVencida(StatusReserva.ATIVA, HOJE)).thenReturn(List.of(2L, 1L));

        service.expirarVencidas();

        var ordem = inOrder(veiculoRepository);
        ordem.verify(veiculoRepository).travarPorId(1L);
        ordem.verify(veiculoRepository).travarPorId(2L);
    }

    @Test
    void expirarVencidas_contaSoAsQueExpirou() {
        veiculo.setStatus(StatusVeiculo.RESERVADO);
        when(repository.veiculosComReservaVencida(StatusReserva.ATIVA, HOJE)).thenReturn(List.of(1L));
        when(veiculoRepository.travarPorId(1L)).thenReturn(Optional.of(veiculo));
        when(repository.findByVeiculoIdAndStatus(1L, StatusReserva.ATIVA))
                .thenReturn(Optional.of(reserva(HOJE.minusDays(2))));

        assertThat(service.expirarVencidas()).isEqualTo(1);
        assertThat(veiculo.getStatus()).isEqualTo(StatusVeiculo.DISPONIVEL);
    }

    // Reserva cancelada ou vendida entre a consulta e a trava do veiculo nao conta como expirada.
    @Test
    void expirarVencidas_reservaJaFechadaNoMeioTempo_naoConta() {
        when(repository.veiculosComReservaVencida(StatusReserva.ATIVA, HOJE)).thenReturn(List.of(1L));
        when(veiculoRepository.travarPorId(1L)).thenReturn(Optional.of(veiculo));
        when(repository.findByVeiculoIdAndStatus(1L, StatusReserva.ATIVA)).thenReturn(Optional.empty());

        assertThat(service.expirarVencidas()).isZero();
    }

    // ---- apoio ----

    private void prepararCriacao() {
        when(veiculoRepository.travarPorId(1L)).thenReturn(Optional.of(veiculo));
        when(clienteRepository.findById(5L)).thenReturn(Optional.of(cliente));
    }

    private void prepararVendedorDoCorpo() {
        when(funcionarioRepository.findByCargoAndStatusOrderByNomeAsc(Cargo.VENDEDOR, StatusFuncionario.ATIVO))
                .thenReturn(List.of(alan));
    }

    private void prepararCancelamento(Reserva reserva) {
        when(repository.veiculoDaReserva(7L)).thenReturn(Optional.of(1L));
        when(veiculoRepository.travarPorId(1L)).thenReturn(Optional.of(veiculo));
        when(repository.findById(7L)).thenReturn(Optional.of(reserva));
    }

    private ReservaRequest req(String sinal, LocalDate validaAte) {
        return new ReservaRequest(1L, 5L, null, 10L, new BigDecimal(sinal), validaAte);
    }

    private Reserva reserva(LocalDate validaAte) {
        Reserva r = new Reserva();
        r.setVeiculo(veiculo);
        r.setCliente(cliente);
        r.setVendedor(alan);
        r.setValorSinal(new BigDecimal("1000.00"));
        r.setValidaAte(validaAte);
        r.setStatus(StatusReserva.ATIVA);
        return r;
    }

    private static Veiculo veiculo(StatusVeiculo status) {
        Veiculo v = new Veiculo();
        v.setId(1L);
        v.setMarca("Honda");
        v.setModelo("Civic");
        v.setAno(2022);
        v.setPreco(new BigDecimal("100000.00"));
        v.setStatus(status);
        return v;
    }

    private static Funcionario vendedor(Long id, String nome) {
        Funcionario f = new Funcionario();
        f.setId(id);
        f.setNome(nome);
        f.setCargo(Cargo.VENDEDOR);
        f.setStatus(StatusFuncionario.ATIVO);
        return f;
    }
}
