package br.com.autosystem.venda;

import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.cliente.ClienteRepository;
import br.com.autosystem.cliente.ClienteService;
import br.com.autosystem.cliente.dto.ClienteRequest;
import br.com.autosystem.commons.Fuso;
import br.com.autosystem.commons.exception.BusinessException;
import br.com.autosystem.commons.exception.EntityNotFoundException;
import br.com.autosystem.commons.exception.ValidacaoException;
import br.com.autosystem.configuracao.LimitesDeTeste;
import br.com.autosystem.consorcio.ConsorcioRepository;
import br.com.autosystem.financeiro.FormaPagamento;
import br.com.autosystem.financeiro.LancamentoService;
import br.com.autosystem.financeiro.VendaNoCaixa;
import br.com.autosystem.financiamento.Financiamento;
import br.com.autosystem.financiamento.FinanciamentoRepository;
import br.com.autosystem.financiamento.FinanciamentoService;
import br.com.autosystem.financiamento.StatusFinanciamento;
import br.com.autosystem.funcionario.Cargo;
import br.com.autosystem.funcionario.Funcionario;
import br.com.autosystem.funcionario.FuncionarioRepository;
import br.com.autosystem.funcionario.StatusFuncionario;
import br.com.autosystem.indicador.IndicadorService;
import br.com.autosystem.parceiro.Parceiro;
import br.com.autosystem.reserva.Reserva;
import br.com.autosystem.reserva.ReservaService;
import br.com.autosystem.reserva.StatusReserva;
import br.com.autosystem.veiculo.StatusVeiculo;
import br.com.autosystem.veiculo.Veiculo;
import br.com.autosystem.veiculo.VeiculoRepository;
import br.com.autosystem.venda.dto.VendaRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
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
class VendaServiceTest {

    @Mock
    VendaRepository vendaRepository;
    @Mock
    VeiculoRepository veiculoRepository;
    @Mock
    ClienteRepository clienteRepository;
    // Usado so para resolver o vinculo do vendedor quando quem registra e admin/gerente;
    // sem stub, devolve lista vazia -> venda gravada sem vendedor_id.
    @Mock
    FuncionarioRepository funcionarioRepository;
    // Teto de desconto vem das configuracoes (card #107); nos testes fixo em 10%, que e o padrao.
    @Mock
    br.com.autosystem.configuracao.ConfiguracaoService configuracaoService;
    @Mock
    ReservaService reservaService;
    @Mock
    ClienteService clienteService;
    @Mock
    FinanciamentoRepository financiamentoRepository;
    @Mock
    FinanciamentoService financiamentoService;
    @Mock
    ConsorcioRepository consorcioRepository;
    @Mock
    LancamentoService lancamentoService;
    @Mock
    IndicadorService indicadorService;
    // "Hoje" do servico: 12/09/2026, dois dias depois da data das vendas dos testes.
    @Spy
    Clock clock = Clock.fixed(Instant.parse("2026-09-12T15:00:00Z"), Fuso.PADRAO);
    @InjectMocks
    VendaService service;

    private Funcionario alan;

    // Registrar exige que o nome do corpo resolva para exatamente um vendedor ativo. lenient porque
    // os testes que param antes (veiculo/cliente inexistente, desconto invalido) nao chegam a usar.
    @BeforeEach
    void vendedorAtivo() {
        alan = new Funcionario();
        alan.setId(9L);
        alan.setNome("Alan Ferreira");
        alan.setComissao(new BigDecimal("1.50"));
        lenient().when(funcionarioRepository
                        .findByCargoAndStatusOrderByNomeAsc(Cargo.VENDEDOR, StatusFuncionario.ATIVO))
                .thenReturn(List.of(alan));
        lenient().when(configuracaoService.limiteDesconto()).thenReturn(new BigDecimal("10.00"));
        lenient().when(configuracaoService.limites()).thenReturn(LimitesDeTeste.PADRAO);
    }

    private Veiculo veiculo(StatusVeiculo status) {
        Veiculo v = new Veiculo();
        v.setId(1L);
        v.setMarca("Honda");
        v.setModelo("Civic");
        v.setAno(2021);
        v.setCor("Prata");
        v.setQuilometragem(1000);
        v.setPreco(new BigDecimal("100000.00"));
        v.setStatus(status);
        return v;
    }

    private Cliente cliente() {
        Cliente c = new Cliente();
        c.setId(2L);
        c.setNome("Ana Souza");
        c.setCpf("52998224725");
        c.setTelefone("34999990000");
        return c;
    }

    private VendaRequest req() {
        return req("95000.00", FormaPagamentoVenda.AVISTA);
    }

    // financiamento_id 5 quando a forma e financiamento (ver financiamentoAprovado), senao nenhum.
    private VendaRequest req(String valor, FormaPagamentoVenda forma) {
        return new VendaRequest(1L, 2L, null, "Alan Ferreira", new BigDecimal(valor),
                LocalDate.of(2026, 9, 10), forma, forma == FormaPagamentoVenda.FINANCIAMENTO ? 5L : null, null, null);
    }

    // Contrato aprovado do mesmo cliente e veiculo, sem vendedor: usavel na venda.
    // Contrato aprovado que financia exatamente o valor da venda (regra conferida no registro).
    private Financiamento financiamentoAprovado(Veiculo v, String valorDaVenda) {
        Financiamento f = new Financiamento();
        f.setId(5L);
        f.setCliente(cliente());
        f.setVeiculo(v);
        f.setValorVeiculo(new BigDecimal(valorDaVenda));
        f.setBanco(new Parceiro());
        f.setValorParcela(new BigDecimal("2000.00"));
        f.setStatus(StatusFinanciamento.APROVADO);
        when(financiamentoRepository.travarPorId(5L)).thenReturn(Optional.of(f));
        return f;
    }

    @Test
    void registrar_marcaVeiculoComoVendido_eCalculaDiferenca() {
        Veiculo v = veiculo(StatusVeiculo.DISPONIVEL);
        when(veiculoRepository.travarPorId(1L)).thenReturn(Optional.of(v));
        when(clienteRepository.findById(2L)).thenReturn(Optional.of(cliente()));
        when(vendaRepository.save(any(Venda.class))).thenAnswer(inv -> inv.getArgument(0));

        var resp = service.registrar(req()).venda().resumo();

        assertThat(v.getStatus()).isEqualTo(StatusVeiculo.VENDIDO);
        assertThat(resp.diferenca()).isEqualByComparingTo("-5000.00"); // 95000 - 100000 = desconto
        verify(vendaRepository).save(any(Venda.class));
    }

    @Test
    void registrar_arredondaValorVendaParaDuasCasas() {
        Veiculo v = veiculo(StatusVeiculo.DISPONIVEL);
        when(veiculoRepository.travarPorId(1L)).thenReturn(Optional.of(v));
        when(clienteRepository.findById(2L)).thenReturn(Optional.of(cliente()));
        when(vendaRepository.save(any(Venda.class))).thenAnswer(inv -> inv.getArgument(0));

        var req = req("95000.5", FormaPagamentoVenda.AVISTA);
        var resp = service.registrar(req).venda().resumo();

        assertThat(resp.valorVenda()).isEqualByComparingTo("95000.50");
        assertThat(resp.valorVenda().scale()).isEqualTo(2);
    }

    @Test
    void registrar_veiculoJaVendido_lancaBusinessException_eNaoSalva() {
        when(veiculoRepository.travarPorId(1L)).thenReturn(Optional.of(veiculo(StatusVeiculo.VENDIDO)));

        assertThatThrownBy(() -> service.registrar(req()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("já foi vendido");

        verify(vendaRepository, never()).save(any());
    }

    // Decisao do P.O. de 05/11/2026: veiculo reservado so vai para o cliente da reserva.
    @Test
    void registrar_veiculoReservadoParaOutroCliente_lancaBusinessException_eNaoSalva() {
        Veiculo v = veiculo(StatusVeiculo.RESERVADO);
        when(veiculoRepository.travarPorId(1L)).thenReturn(Optional.of(v));
        when(clienteRepository.findById(2L)).thenReturn(Optional.of(cliente()));
        when(reservaService.vigente(v)).thenReturn(Optional.of(reservaPara(99L)));

        assertThatThrownBy(() -> service.registrar(req()))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Este veículo está reservado para outro cliente até 20/09/2026.");
        verify(vendaRepository, never()).save(any());
    }

    @Test
    void registrar_veiculoReservadoParaOProprioCliente_vende_eConverteAReserva() {
        Veiculo v = veiculo(StatusVeiculo.RESERVADO);
        Reserva reserva = reservaPara(2L);
        when(veiculoRepository.travarPorId(1L)).thenReturn(Optional.of(v));
        when(clienteRepository.findById(2L)).thenReturn(Optional.of(cliente()));
        when(reservaService.vigente(v)).thenReturn(Optional.of(reserva));
        when(vendaRepository.save(any(Venda.class))).thenAnswer(inv -> inv.getArgument(0));

        service.registrar(req());

        assertThat(v.getStatus()).isEqualTo(StatusVeiculo.VENDIDO);
        verify(reservaService).converter(reserva);
    }

    private Reserva reservaPara(Long clienteId) {
        Cliente dono = new Cliente();
        dono.setId(clienteId);
        Reserva r = new Reserva();
        r.setCliente(dono);
        r.setValidaAte(LocalDate.of(2026, 9, 20));
        r.setStatus(StatusReserva.ATIVA);
        return r;
    }

    @Test
    void registrar_veiculoInexistente_lancaEntityNotFound() {
        when(veiculoRepository.travarPorId(1L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.registrar(req())).isInstanceOf(EntityNotFoundException.class);
        verify(vendaRepository, never()).save(any());
    }

    @Test
    void registrar_clienteInexistente_lancaEntityNotFound() {
        when(veiculoRepository.travarPorId(1L)).thenReturn(Optional.of(veiculo(StatusVeiculo.DISPONIVEL)));
        when(clienteRepository.findById(2L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.registrar(req())).isInstanceOf(EntityNotFoundException.class);
        verify(vendaRepository, never()).save(any());
    }

    @Test
    void registrar_descontoEmFormaNaoAVista_lancaValidacao_eNaoSalva() {
        when(veiculoRepository.travarPorId(1L)).thenReturn(Optional.of(veiculo(StatusVeiculo.DISPONIVEL)));

        // 95000 num carro de 100000 = 5% de desconto, mas a forma nao e a vista.
        var req = req("95000.00", FormaPagamentoVenda.FINANCIAMENTO);

        ValidacaoException ex = catchThrowableOfType(() -> service.registrar(req), ValidacaoException.class);
        assertThat(ex.getCampos()).containsEntry("valor_venda", "Desconto é permitido somente em vendas à vista.");
        verify(vendaRepository, never()).save(any());
    }

    @Test
    void registrar_descontoAVistaAcimaDoTeto_lancaValidacao_eNaoSalva() {
        when(veiculoRepository.travarPorId(1L)).thenReturn(Optional.of(veiculo(StatusVeiculo.DISPONIVEL)));

        // 85000 num carro de 100000 = 15% de desconto, acima do teto de 10%.
        var req = req("85000.00", FormaPagamentoVenda.AVISTA);

        ValidacaoException ex = catchThrowableOfType(() -> service.registrar(req), ValidacaoException.class);
        assertThat(ex.getCampos()).containsEntry("valor_venda",
                "O desconto de 15,00% ultrapassa o limite permitido de 10,00%.");
        verify(vendaRepository, never()).save(any());
    }

    @Test
    void registrar_descontoAVistaNoLimite_ehPermitido() {
        Veiculo v = veiculo(StatusVeiculo.DISPONIVEL);
        when(veiculoRepository.travarPorId(1L)).thenReturn(Optional.of(v));
        when(clienteRepository.findById(2L)).thenReturn(Optional.of(cliente()));
        when(vendaRepository.save(any(Venda.class))).thenAnswer(inv -> inv.getArgument(0));

        // 90000 num carro de 100000 = exatamente 10% -> no limite, permitido.
        var req = req("90000.00", FormaPagamentoVenda.AVISTA);

        service.registrar(req);
        assertThat(v.getStatus()).isEqualTo(StatusVeiculo.VENDIDO);
    }

    @Test
    void registrar_agioEmFormaNaoAVista_ehPermitido() {
        Veiculo v = veiculo(StatusVeiculo.DISPONIVEL);
        when(veiculoRepository.travarPorId(1L)).thenReturn(Optional.of(v));
        when(clienteRepository.findById(2L)).thenReturn(Optional.of(cliente()));
        when(vendaRepository.save(any(Venda.class))).thenAnswer(inv -> inv.getArgument(0));

        financiamentoAprovado(v, "110000.00");
        // Venda acima da tabela (agio) nao e desconto -> livre em qualquer forma.
        var req = req("110000.00", FormaPagamentoVenda.FINANCIAMENTO);

        service.registrar(req);
        assertThat(v.getStatus()).isEqualTo(StatusVeiculo.VENDIDO);
    }

    // Sinal de diferenca (decisao b) do P.O., 18/09/2026): valor_venda - preco de tabela.
    // Negativo = desconto, positivo = agio, zero = preco de tabela. A tela de Vendas depende
    // desse sinal para rotular "Desconto" ou "Acima da tabela".
    @Test
    void diferenca_descontoEhNegativa_agioEhPositiva_eTabelaEhZero() {
        Veiculo v = veiculo(StatusVeiculo.DISPONIVEL);
        when(veiculoRepository.travarPorId(1L)).thenReturn(Optional.of(v));
        when(clienteRepository.findById(2L)).thenReturn(Optional.of(cliente()));
        when(vendaRepository.save(any(Venda.class))).thenAnswer(inv -> inv.getArgument(0));

        // 95.000 num carro de 100.000 -> desconto de 5.000
        var desconto = service.registrar(req()).venda().resumo();
        assertThat(desconto.diferenca()).isEqualByComparingTo("-5000.00");

        v.setStatus(StatusVeiculo.DISPONIVEL);
        financiamentoAprovado(v, "110000.00");
        var agio = service.registrar(req("110000.00", FormaPagamentoVenda.FINANCIAMENTO)).venda().resumo();
        assertThat(agio.diferenca()).isEqualByComparingTo("10000.00");

        v.setStatus(StatusVeiculo.DISPONIVEL);
        var tabela = service.registrar(req("100000.00", FormaPagamentoVenda.AVISTA)).venda().resumo();
        assertThat(tabela.diferenca()).isEqualByComparingTo("0.00");
    }
    // Decisao do P.O. de 18/09/2026: a venda manda para o caixa a entrada (a vista entra como pix) e
    // os dados da comissao do vendedor, na mesma transacao.
    @Test
    void registrar_aVista_mandaEntradaPixEComissaoDoVendedorParaOCaixa() {
        Veiculo v = veiculo(StatusVeiculo.DISPONIVEL);
        when(veiculoRepository.travarPorId(1L)).thenReturn(Optional.of(v));
        when(clienteRepository.findById(2L)).thenReturn(Optional.of(cliente()));
        when(vendaRepository.save(any(Venda.class))).thenAnswer(inv -> {
            Venda venda = inv.getArgument(0);
            venda.setId(77L);
            return venda;
        });

        service.registrar(req());

        ArgumentCaptor<VendaNoCaixa> caixa = ArgumentCaptor.forClass(VendaNoCaixa.class);
        verify(lancamentoService).registrarVenda(caixa.capture());
        assertThat(caixa.getValue()).isEqualTo(new VendaNoCaixa(77L, 1L, "Honda", "Civic",
                new BigDecimal("95000.00"), LocalDate.of(2026, 9, 10), FormaPagamento.PIX,
                9L, "Alan Ferreira", new BigDecimal("1.50")));
    }

    // store.ts:1060-1067: o contrato usado na venda ganha o vendedor (quando nao tinha) e fica ativo.
    @Test
    void registrar_comFinanciamento_vinculaVendedorAtivaContratoELancaFormaFinanciamento() {
        Veiculo v = veiculo(StatusVeiculo.DISPONIVEL);
        when(veiculoRepository.travarPorId(1L)).thenReturn(Optional.of(v));
        when(clienteRepository.findById(2L)).thenReturn(Optional.of(cliente()));
        when(vendaRepository.save(any(Venda.class))).thenAnswer(inv -> inv.getArgument(0));
        Financiamento f = financiamentoAprovado(v, "100000.00");

        var resp = service.registrar(req("100000.00", FormaPagamentoVenda.FINANCIAMENTO)).venda().resumo();

        assertThat(f.getVendedor()).isSameAs(alan);
        assertThat(f.getStatus()).isEqualTo(StatusFinanciamento.AGUARDANDO_PRIMEIRA_PARCELA);
        assertThat(resp.formaPagamento()).isEqualTo(FormaPagamentoVenda.FINANCIAMENTO);
        assertThat(resp.financiamentoId()).isEqualTo(5L);
        ArgumentCaptor<VendaNoCaixa> caixa = ArgumentCaptor.forClass(VendaNoCaixa.class);
        verify(lancamentoService).registrarVenda(caixa.capture());
        assertThat(caixa.getValue().forma()).isEqualTo(FormaPagamento.FINANCIAMENTO);
    }

    @Test
    void registrar_vendedorQueNaoEhVendedorAtivo_lancaValidacaoComAMensagemDoFront_eNaoSalva() {
        when(veiculoRepository.travarPorId(1L)).thenReturn(Optional.of(veiculo(StatusVeiculo.DISPONIVEL)));
        var req = new VendaRequest(1L, 2L, null, "Fulano", new BigDecimal("95000.00"),
                LocalDate.of(2026, 9, 10), FormaPagamentoVenda.AVISTA, null, null, null);

        ValidacaoException ex = catchThrowableOfType(() -> service.registrar(req), ValidacaoException.class);
        assertThat(ex.getCampos()).containsEntry("vendedor", "Selecione um vendedor ativo cadastrado.");
        verify(vendaRepository, never()).save(any());
    }

    @Test
    void registrar_comClienteIdEClienteEmbutido_lancaValidacao_eNaoSalva() {
        when(veiculoRepository.travarPorId(1L)).thenReturn(Optional.of(veiculo(StatusVeiculo.DISPONIVEL)));
        var novo = new ClienteRequest("Bia", "52998224725", "34999990000", null);
        var req = new VendaRequest(1L, 2L, novo, "Alan Ferreira", new BigDecimal("95000.00"),
                LocalDate.of(2026, 9, 10), FormaPagamentoVenda.AVISTA, null, null, null);

        ValidacaoException ex = catchThrowableOfType(() -> service.registrar(req), ValidacaoException.class);
        assertThat(ex.getCampos()).containsKey("cliente_id");
        verify(vendaRepository, never()).save(any());
        verify(clienteService, never()).criar(any());
    }
}
