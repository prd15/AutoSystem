package br.com.autosystem.venda;

import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.cliente.ClienteRepository;
import br.com.autosystem.commons.exception.BusinessException;
import br.com.autosystem.commons.exception.EntityNotFoundException;
import br.com.autosystem.commons.exception.ValidacaoException;
import br.com.autosystem.funcionario.Cargo;
import br.com.autosystem.funcionario.Funcionario;
import br.com.autosystem.funcionario.FuncionarioRepository;
import br.com.autosystem.funcionario.StatusFuncionario;
import br.com.autosystem.veiculo.StatusVeiculo;
import br.com.autosystem.veiculo.Veiculo;
import br.com.autosystem.veiculo.VeiculoRepository;
import br.com.autosystem.venda.dto.VendaRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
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
    @InjectMocks
    VendaService service;

    // Registrar exige que o nome do corpo resolva para exatamente um vendedor ativo. lenient porque
    // os testes que param antes (veiculo/cliente inexistente, desconto invalido) nao chegam a usar.
    @BeforeEach
    void vendedorAtivo() {
        Funcionario f = new Funcionario();
        f.setId(9L);
        f.setNome("Alan Ferreira");
        lenient().when(funcionarioRepository
                        .findByCargoAndStatusOrderByNomeAsc(Cargo.VENDEDOR, StatusFuncionario.ATIVO))
                .thenReturn(List.of(f));
        lenient().when(configuracaoService.limiteDesconto()).thenReturn(new BigDecimal("10.00"));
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
        return new VendaRequest(1L, 2L, "Alan Ferreira", new BigDecimal("95000.00"),
                LocalDate.of(2026, 9, 10), FormaPagamentoVenda.AVISTA);
    }

    @Test
    void registrar_marcaVeiculoComoVendido_eCalculaDiferenca() {
        Veiculo v = veiculo(StatusVeiculo.DISPONIVEL);
        when(veiculoRepository.findById(1L)).thenReturn(Optional.of(v));
        when(clienteRepository.findById(2L)).thenReturn(Optional.of(cliente()));
        when(vendaRepository.save(any(Venda.class))).thenAnswer(inv -> inv.getArgument(0));

        var resp = service.registrar(req());

        assertThat(v.getStatus()).isEqualTo(StatusVeiculo.VENDIDO);
        assertThat(resp.diferenca()).isEqualByComparingTo("-5000.00"); // 95000 - 100000 = desconto
        verify(vendaRepository).save(any(Venda.class));
    }

    @Test
    void registrar_arredondaValorVendaParaDuasCasas() {
        Veiculo v = veiculo(StatusVeiculo.DISPONIVEL);
        when(veiculoRepository.findById(1L)).thenReturn(Optional.of(v));
        when(clienteRepository.findById(2L)).thenReturn(Optional.of(cliente()));
        when(vendaRepository.save(any(Venda.class))).thenAnswer(inv -> inv.getArgument(0));

        var req = new VendaRequest(1L, 2L, "Alan Ferreira", new BigDecimal("95000.5"),
                LocalDate.of(2026, 9, 10), FormaPagamentoVenda.AVISTA);
        var resp = service.registrar(req);

        assertThat(resp.valorVenda()).isEqualByComparingTo("95000.50");
        assertThat(resp.valorVenda().scale()).isEqualTo(2);
    }

    @Test
    void registrar_veiculoJaVendido_lancaBusinessException_eNaoSalva() {
        when(veiculoRepository.findById(1L)).thenReturn(Optional.of(veiculo(StatusVeiculo.VENDIDO)));
        when(clienteRepository.findById(2L)).thenReturn(Optional.of(cliente()));

        assertThatThrownBy(() -> service.registrar(req()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("já foi vendido");

        verify(vendaRepository, never()).save(any());
    }

    @Test
    void registrar_veiculoInexistente_lancaEntityNotFound() {
        when(veiculoRepository.findById(1L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.registrar(req())).isInstanceOf(EntityNotFoundException.class);
        verify(vendaRepository, never()).save(any());
    }

    @Test
    void registrar_clienteInexistente_lancaEntityNotFound() {
        when(veiculoRepository.findById(1L)).thenReturn(Optional.of(veiculo(StatusVeiculo.DISPONIVEL)));
        when(clienteRepository.findById(2L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.registrar(req())).isInstanceOf(EntityNotFoundException.class);
        verify(vendaRepository, never()).save(any());
    }

    @Test
    void registrar_descontoEmFormaNaoAVista_lancaValidacao_eNaoSalva() {
        when(veiculoRepository.findById(1L)).thenReturn(Optional.of(veiculo(StatusVeiculo.DISPONIVEL)));
        when(clienteRepository.findById(2L)).thenReturn(Optional.of(cliente()));

        // 95000 num carro de 100000 = 5% de desconto, mas a forma nao e a vista.
        var req = new VendaRequest(1L, 2L, "Alan Ferreira", new BigDecimal("95000.00"),
                LocalDate.of(2026, 9, 10), FormaPagamentoVenda.FINANCIAMENTO);

        ValidacaoException ex = catchThrowableOfType(() -> service.registrar(req), ValidacaoException.class);
        assertThat(ex.getCampos()).containsEntry("valor_venda", "Desconto é permitido somente em vendas à vista.");
        verify(vendaRepository, never()).save(any());
    }

    @Test
    void registrar_descontoAVistaAcimaDoTeto_lancaValidacao_eNaoSalva() {
        when(veiculoRepository.findById(1L)).thenReturn(Optional.of(veiculo(StatusVeiculo.DISPONIVEL)));
        when(clienteRepository.findById(2L)).thenReturn(Optional.of(cliente()));

        // 85000 num carro de 100000 = 15% de desconto, acima do teto de 10%.
        var req = new VendaRequest(1L, 2L, "Alan Ferreira", new BigDecimal("85000.00"),
                LocalDate.of(2026, 9, 10), FormaPagamentoVenda.AVISTA);

        ValidacaoException ex = catchThrowableOfType(() -> service.registrar(req), ValidacaoException.class);
        assertThat(ex.getCampos()).containsEntry("valor_venda",
                "O desconto de 15,00% ultrapassa o limite permitido de 10,00%.");
        verify(vendaRepository, never()).save(any());
    }

    @Test
    void registrar_descontoAVistaNoLimite_ehPermitido() {
        Veiculo v = veiculo(StatusVeiculo.DISPONIVEL);
        when(veiculoRepository.findById(1L)).thenReturn(Optional.of(v));
        when(clienteRepository.findById(2L)).thenReturn(Optional.of(cliente()));
        when(vendaRepository.save(any(Venda.class))).thenAnswer(inv -> inv.getArgument(0));

        // 90000 num carro de 100000 = exatamente 10% -> no limite, permitido.
        var req = new VendaRequest(1L, 2L, "Alan Ferreira", new BigDecimal("90000.00"),
                LocalDate.of(2026, 9, 10), FormaPagamentoVenda.AVISTA);

        service.registrar(req);
        assertThat(v.getStatus()).isEqualTo(StatusVeiculo.VENDIDO);
    }

    @Test
    void registrar_agioEmFormaNaoAVista_ehPermitido() {
        Veiculo v = veiculo(StatusVeiculo.DISPONIVEL);
        when(veiculoRepository.findById(1L)).thenReturn(Optional.of(v));
        when(clienteRepository.findById(2L)).thenReturn(Optional.of(cliente()));
        when(vendaRepository.save(any(Venda.class))).thenAnswer(inv -> inv.getArgument(0));

        // Venda acima da tabela (agio) nao e desconto -> livre em qualquer forma.
        var req = new VendaRequest(1L, 2L, "Alan Ferreira", new BigDecimal("110000.00"),
                LocalDate.of(2026, 9, 10), FormaPagamentoVenda.FINANCIAMENTO);

        service.registrar(req);
        assertThat(v.getStatus()).isEqualTo(StatusVeiculo.VENDIDO);
    }

    // Sinal de diferenca (decisao b) do P.O., 18/09/2026): valor_venda - preco de tabela.
    // Negativo = desconto, positivo = agio, zero = preco de tabela. A tela de Vendas depende
    // desse sinal para rotular "Desconto" ou "Acima da tabela".
    @Test
    void diferenca_descontoEhNegativa_agioEhPositiva_eTabelaEhZero() {
        Veiculo v = veiculo(StatusVeiculo.DISPONIVEL);
        when(veiculoRepository.findById(1L)).thenReturn(Optional.of(v));
        when(clienteRepository.findById(2L)).thenReturn(Optional.of(cliente()));
        when(vendaRepository.save(any(Venda.class))).thenAnswer(inv -> inv.getArgument(0));

        // 95.000 num carro de 100.000 -> desconto de 5.000
        var desconto = service.registrar(req());
        assertThat(desconto.diferenca()).isEqualByComparingTo("-5000.00");

        v.setStatus(StatusVeiculo.DISPONIVEL);
        var agio = service.registrar(new VendaRequest(1L, 2L, "Alan Ferreira",
                new BigDecimal("110000.00"), LocalDate.of(2026, 9, 10), FormaPagamentoVenda.FINANCIAMENTO));
        assertThat(agio.diferenca()).isEqualByComparingTo("10000.00");

        v.setStatus(StatusVeiculo.DISPONIVEL);
        var tabela = service.registrar(new VendaRequest(1L, 2L, "Alan Ferreira",
                new BigDecimal("100000.00"), LocalDate.of(2026, 9, 10), FormaPagamentoVenda.AVISTA));
        assertThat(tabela.diferenca()).isEqualByComparingTo("0.00");
    }
}
