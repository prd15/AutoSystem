package br.com.autosystem.financeiro;

import br.com.autosystem.IntegracaoTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato de /api/comissoes (card C2): agrupamento por vendedor e quitação em lote.
@AutoConfigureMockMvc(addFilters = false)
class ComissaoContratoTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;

    private Long alan;
    private Long comissaoPendenteAlan;

    @BeforeEach
    void seed() {
        alan = vendedorAtivo("Alan Ferreira");
        Long beatriz = vendedorAtivo("Beatriz Ramos");
        Long cliente = jdbc.queryForObject(
                "INSERT INTO clientes (nome, cpf, telefone) VALUES ('Cliente X', '52998224725', '34999990000') RETURNING id",
                Long.class);

        Long v1 = venda("AAA0001", cliente, "Alan Ferreira", alan, "100000.00", LocalDate.of(2026, 9, 3));
        Long v2 = venda("AAA0002", cliente, "Alan Ferreira", alan, "50000.00", LocalDate.of(2026, 9, 10));
        Long v3 = venda("BBB0003", cliente, "Beatriz Ramos", beatriz, "200000.00", LocalDate.of(2026, 9, 12));

        comissaoPendenteAlan = comissao(v1, alan, "1800.00", LocalDate.of(2026, 9, 30), null);
        comissao(v2, alan, "900.00", LocalDate.of(2026, 9, 30), LocalDate.of(2026, 9, 15));
        comissao(v3, beatriz, "4000.00", LocalDate.of(2026, 9, 30), null);

        // Lançamento de outra categoria (entrada da venda) não entra nas comissões.
        jdbc.update("""
                INSERT INTO lancamentos (tipo, categoria, descricao, valor, vencimento, pago_em, status, forma, venda_id)
                VALUES ('entrada', 'venda', 'Venda', 100000.00, DATE '2026-09-03', DATE '2026-09-03', 'pago', 'pix', ?)""",
                v1);
    }

    private Long venda(String placa, Long clienteId, String vendedor, Long vendedorId, String valor, LocalDate data) {
        Long veiculo = jdbc.queryForObject("""
                INSERT INTO veiculos (marca, modelo, ano, cor, quilometragem, preco, placa, status)
                VALUES ('Honda', 'Civic', 2022, 'Prata', 1000, 100000.00, ?, 'vendido') RETURNING id""",
                Long.class, placa);
        return jdbc.queryForObject("""
                INSERT INTO vendas (veiculo_id, cliente_id, vendedor, valor_venda, data_venda, vendedor_id)
                VALUES (?, ?, ?, ?, ?, ?) RETURNING id""",
                Long.class, veiculo, clienteId, vendedor, new BigDecimal(valor), data, vendedorId);
    }

    // Comissão da venda: com pagoEm vira paga (pix); sem, fica pendente.
    private Long comissao(Long vendaId, Long vendedorId, String valor, LocalDate vencimento, LocalDate pagoEm) {
        return jdbc.queryForObject("""
                INSERT INTO lancamentos (tipo, categoria, descricao, valor, vencimento, pago_em, status, forma, venda_id, vendedor_id)
                VALUES ('saida', 'comissao', 'Comissão', ?, ?, ?, ?, ?, ?, ?) RETURNING id""",
                Long.class, new BigDecimal(valor), vencimento, pagoEm,
                pagoEm != null ? "pago" : "pendente", pagoEm != null ? "pix" : null, vendaId, vendedorId);
    }

    private ResultActions pagar(String vendedor, String forma) throws Exception {
        return mockMvc.perform(post("/api/comissoes/pagar").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"vendedor":"%s","forma":"%s"}""".formatted(vendedor, forma)));
    }

    @Test
    void listar_agrupaPorVendedor_ordenaPorGerada_eSomaFaturamentoDasVendas() throws Exception {
        mockMvc.perform(get("/api/comissoes").param("de", "2026-09-01").param("ate", "2026-09-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].vendedor").value("Beatriz Ramos"))
                .andExpect(jsonPath("$[0].vendas").value(1))
                .andExpect(jsonPath("$[0].faturamento").value(200000.00))
                .andExpect(jsonPath("$[0].gerada").value(4000.00))
                .andExpect(jsonPath("$[0].pendente").value(4000.00))
                .andExpect(jsonPath("$[0].paga").value(0.00))
                .andExpect(jsonPath("$[1].vendedor").value("Alan Ferreira"))
                .andExpect(jsonPath("$[1].vendas").value(2))
                .andExpect(jsonPath("$[1].faturamento").value(150000.00))
                .andExpect(jsonPath("$[1].gerada").value(2700.00))
                .andExpect(jsonPath("$[1].paga").value(900.00))
                .andExpect(jsonPath("$[1].pendente").value(1800.00))
                .andExpect(jsonPath("$[1].itens.length()").value(2))
                .andExpect(jsonPath("$[1].itens[0].categoria").value("comissao"))
                .andExpect(jsonPath("$[1].itens[0].vendedor").value("Alan Ferreira"))
                .andExpect(jsonPath("$[1].itens[0].venda_id").isNumber());
    }

    @Test
    void listar_respeitaOPeriodo() throws Exception {
        comissao(null, alan, "700.00", LocalDate.of(2026, 8, 31), null); // fora do período

        mockMvc.perform(get("/api/comissoes").param("de", "2026-09-01").param("ate", "2026-09-30"))
                .andExpect(jsonPath("$[1].vendedor").value("Alan Ferreira"))
                .andExpect(jsonPath("$[1].gerada").value(2700.00));
    }

    @Test
    void pagar_quitaTodasAsPendentesDoVendedor_eDevolveOTotal() throws Exception {
        pagar("Alan Ferreira", "pix")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_pago").value(1800.00));

        Map<String, Object> linha = jdbc.queryForMap(
                "SELECT status, forma, pago_em FROM lancamentos WHERE id = ?", comissaoPendenteAlan);
        assertThat(linha.get("status")).isEqualTo("pago");
        assertThat(linha.get("forma")).isEqualTo("pix");
        assertThat(linha.get("pago_em")).isNotNull();

        // Sem período: tudo entra; o outro vendedor continua intacto.
        mockMvc.perform(get("/api/comissoes"))
                .andExpect(jsonPath("$[0].vendedor").value("Beatriz Ramos"))
                .andExpect(jsonPath("$[0].pendente").value(4000.00))
                .andExpect(jsonPath("$[1].vendedor").value("Alan Ferreira"))
                .andExpect(jsonPath("$[1].paga").value(2700.00))
                .andExpect(jsonPath("$[1].pendente").value(0.00));
    }

    @Test
    void pagar_segundaVez_naoPagaNemSomaDeNovo() throws Exception {
        pagar("Alan Ferreira", "pix").andExpect(jsonPath("$.total_pago").value(1800.00));
        pagar("Alan Ferreira", "pix").andExpect(jsonPath("$.total_pago").value(0.00));
    }

    @Test
    void pagar_vendedorSemPendentes_devolveZero() throws Exception {
        pagar("Fulano Sem Comissao", "pix")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_pago").value(0.00));
    }

    @Test
    void pagar_semForma_retorna422() throws Exception {
        mockMvc.perform(post("/api/comissoes/pagar").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"vendedor":"Alan Ferreira"}"""))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.forma").value("Informe como foi pago."));
    }

    @Test
    void pagar_formaForaDaLista_retorna422NoCampo() throws Exception {
        pagar("Alan Ferreira", "cheque")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.forma").exists());
    }
}
