package br.com.autosystem.venda;

import br.com.autosystem.IntegracaoTest;
import br.com.autosystem.commons.Fuso;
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
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato do POST /api/vendas/com-financiamento (card D1, store.registrarVendaComNovoFinanciamento):
// cria o contrato (ativo, Tabela Price no servidor) e a venda financiada por ele, mais veiculo
// vendido e caixa, numa transacao so. Filtro de seguranca desligado (= admin).
@AutoConfigureMockMvc(addFilters = false)
class VendaComFinanciamentoContratoTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;

    private Long alan;
    private Long marina;
    private Long nivus;

    @BeforeEach
    void seed() {
        alan = vendedorAtivo("Alan Ferreira");
        marina = jdbc.queryForObject(
                "INSERT INTO clientes (nome, cpf, telefone) VALUES ('Marina Alves Ribeiro', '52998224725', '11988124471') RETURNING id",
                Long.class);
        nivus = jdbc.queryForObject("""
                INSERT INTO veiculos (marca, modelo, ano, cor, quilometragem, preco, placa, status)
                VALUES ('Volkswagen', 'Nivus Highline', 2022, 'Branco', 21040, 112000.00, 'SDF4J77', 'disponivel')
                RETURNING id""", Long.class);
    }

    private static final LocalDate HOJE = LocalDate.now(Fuso.PADRAO);
    private static final LocalDate INICIO = HOJE.plusDays(10);

    private static final String CLIENTE_NOVO =
            "\"cliente\":{\"nome\":\"Bruno Cardoso\",\"cpf\":\"16899535009\",\"telefone\":\"11991432280\"}";

    private String corpo(String cliente, String valorVenda, String valorVeiculo, String entrada, int parcelas,
                         String taxa, String banco) {
        return """
                {"veiculo_id":%d,%s,"vendedor":"Alan Ferreira","valor_venda":%s,"data_venda":"%s",
                 "financiamento":{"banco_id":%s,"valor_veiculo":%s,"entrada":%s,"parcelas":%d,
                                  "taxa_mensal":%s,"inicio":"%s"}}
                """.formatted(nivus, cliente, valorVenda, HOJE, banco, valorVeiculo, entrada, parcelas, taxa, INICIO);
    }

    private String corpoValido() {
        return corpo("\"cliente_id\":" + marina, "112000.00", "112000.00", "25000.00", 48, "0.0189", String.valueOf(bancoParceiro()));
    }

    private ResultActions vender(String corpo) throws Exception {
        return mockMvc.perform(post("/api/vendas/com-financiamento")
                .contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private void nadaGravado(long clientes) {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM vendas", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM lancamentos", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM clientes", Long.class)).isEqualTo(clientes);
        assertThat(jdbc.queryForObject("SELECT status FROM veiculos WHERE id = ?", String.class, nivus))
                .isEqualTo("disponivel");
    }

    @Test
    void cria_contratoAtivoEVendaFinanciada_201ComEnvelope() throws Exception {
        vender(corpoValido())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.venda.forma_pagamento").value("financiamento"))
                .andExpect(jsonPath("$.venda.financiamento_id").isNumber())
                .andExpect(jsonPath("$.venda.financiamento.status").value("aguardando_primeira_parcela"))
                .andExpect(jsonPath("$.venda.financiamento.vendedor").value("Alan Ferreira"))
                .andExpect(jsonPath("$.venda.financiamento.valor_financiado").value(87000.00))
                .andExpect(jsonPath("$.venda.financiamento.primeira_parcela_paga_em").value(nullValue()))
                .andExpect(jsonPath("$.venda.consorcio").value(nullValue()))
                .andExpect(jsonPath("$.indicadores.veiculos_em_estoque").value(0));

        Map<String, Object> f = jdbc.queryForMap("SELECT * FROM financiamentos");
        assertThat(f).containsEntry("status", "aguardando_primeira_parcela").containsEntry("cliente_id", marina)
                .containsEntry("veiculo_id", nivus).containsEntry("vendedor_id", alan).containsEntry("banco_id", bancoParceiro());
        // Tabela Price no servidor: 87.000 a 1,89% a.m. em 48x = 2.773,25; total = parcela × 48.
        assertThat((BigDecimal) f.get("valor_parcela")).isEqualByComparingTo("2773.25");
        assertThat((BigDecimal) f.get("valor_total_financiamento")).isEqualByComparingTo("133116.00");

        Map<String, Object> venda = jdbc.queryForMap("SELECT * FROM vendas");
        assertThat(venda).containsEntry("forma_pagamento", "financiamento")
                .containsEntry("financiamento_id", f.get("id")).containsEntry("vendedor_id", alan);
        assertThat(jdbc.queryForObject("SELECT status FROM veiculos WHERE id = ?", String.class, nivus))
                .isEqualTo("vendido");
        assertThat(jdbc.queryForList("SELECT categoria || ':' || COALESCE(forma, '-') FROM lancamentos ORDER BY id",
                String.class)).containsExactly("venda:financiamento", "comissao:-");
    }

    @Test
    void clienteEmbutido_criadoJuntoComContratoEVenda() throws Exception {
        vender(corpoValido().replace("\"cliente_id\":" + marina, CLIENTE_NOVO))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.venda.cliente.nome").value("Bruno Cardoso"))
                .andExpect(jsonPath("$.venda.financiamento.cliente.nome").value("Bruno Cardoso"));
    }

    // Criterio de aceite: rollback. O cliente embutido ja foi inserido quando o contrato e recusado
    // (409 do veiculo com financiamento): nada da venda pode sobrar, nem o cliente.
    @Test
    void falhaDepoisDeCriarOCliente_desfazTudo() throws Exception {
        jdbc.update("""
                INSERT INTO financiamentos (cliente_id, veiculo_id, banco_id, valor_veiculo, entrada, valor_financiado,
                    parcelas, taxa_mensal, valor_parcela, valor_total_financiamento, inicio, status)
                VALUES (?, ?, ?, 112000.00, 12000.00, 100000.00, 48, 0.018900, 3000.00, 144000.00,
                    DATE '2026-10-05', 'em_analise')""", marina, nivus, bancoParceiro());

        vender(corpoValido().replace("\"cliente_id\":" + marina, CLIENTE_NOVO))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").value("Este veículo já possui um financiamento ativo."));

        nadaGravado(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM financiamentos", Long.class)).isEqualTo(1);
    }

    @Test
    void valorDoVeiculoDiferenteDoValorDaVenda_422() throws Exception {
        vender(corpo("\"cliente_id\":" + marina, "112000.00", "111999.98", "25000.00", 48, "0.0189", String.valueOf(bancoParceiro())))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos['financiamento.valor_veiculo']")
                        .value("O valor do veículo no financiamento deve ser igual ao valor negociado na venda."));
        nadaGravado(1);
    }

    @Test
    void valorDoVeiculoDentroDaToleranciaDeUmCentavo_ehAceito() throws Exception {
        vender(corpo("\"cliente_id\":" + marina, "112000.00", "111999.99", "25000.00", 48, "0.0189", String.valueOf(bancoParceiro())))
                .andExpect(status().isCreated());
    }

    @Test
    void valorDoVeiculoZero_422() throws Exception {
        vender(corpo("\"cliente_id\":" + marina, "112000.00", "0", "0", 48, "0.0189", String.valueOf(bancoParceiro())))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos['financiamento.valor_veiculo']").value("Informe um valor de veículo válido."));
    }

    @Test
    void entradaMaiorOuIgualAoValor_422() throws Exception {
        vender(corpo("\"cliente_id\":" + marina, "112000.00", "112000.00", "112000.00", 48, "0.0189", String.valueOf(bancoParceiro())))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos['financiamento.entrada']").value("A entrada deve ser menor que o valor do veículo."));
    }

    @Test
    void parcelasInvalidas_422() throws Exception {
        vender(corpo("\"cliente_id\":" + marina, "112000.00", "112000.00", "25000.00", 50, "0.0189", String.valueOf(bancoParceiro())))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos['financiamento.parcelas']").value("Selecione uma quantidade de parcelas válida."));
    }

    @Test
    void taxaNegativa_422() throws Exception {
        vender(corpo("\"cliente_id\":" + marina, "112000.00", "112000.00", "25000.00", 48, "-0.01", String.valueOf(bancoParceiro())))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos['financiamento.taxa_mensal']").value("A taxa mensal não pode ser negativa."));
    }

    @Test
    void bancoInativo_422NoCampoDoContrato_eNadaFicaGravado() throws Exception {
        jdbc.update("UPDATE parceiros SET ativo = FALSE WHERE id = ?", bancoParceiro());

        vender(corpoValido())
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos['financiamento.banco_id']")
                        .value("O banco Banco Parceiro está inativo e não pode ser usado em contratos novos."));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM vendas", Integer.class)).isZero();
    }

    @Test
    void semBanco_422() throws Exception {
        vender(corpo("\"cliente_id\":" + marina, "112000.00", "112000.00", "25000.00", 48, "0.0189", "null"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos['financiamento.banco_id']").value("Selecione o banco parceiro."));
    }

    @Test
    void semInicio_422() throws Exception {
        vender(corpoValido().replace("\"inicio\":\"" + INICIO + "\"", "\"inicio\":null"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos['financiamento.inicio']").value("Informe a data da primeira parcela."));
    }

    @Test
    void semFinanciamento_422() throws Exception {
        vender("""
                {"veiculo_id":%d,"cliente_id":%d,"vendedor":"Alan Ferreira","valor_venda":112000.00,
                 "data_venda":"%s"}""".formatted(nivus, marina, HOJE))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.financiamento").value("Informe os dados do financiamento."));
    }

    // Venda financiada nao aceita desconto (regra DESCONTO do card).
    @Test
    void comDesconto_422() throws Exception {
        vender(corpo("\"cliente_id\":" + marina, "110000.00", "110000.00", "25000.00", 48, "0.0189", String.valueOf(bancoParceiro())))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.valor_venda").value("Desconto é permitido somente em vendas à vista."));
    }

    @Test
    void clienteInexistente_404() throws Exception {
        vender(corpoValido().replace("\"cliente_id\":" + marina, "\"cliente_id\":999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Cliente não encontrado."));
    }

    @Test
    void veiculoJaVendido_409() throws Exception {
        jdbc.update("UPDATE veiculos SET status = 'vendido' WHERE id = ?", nivus);

        vender(corpoValido())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").value("Este veículo já foi vendido."));
    }

    @Test
    void vendedorInativo_422() throws Exception {
        jdbc.update("UPDATE funcionarios SET status = 'inativo' WHERE id = ?", alan);

        vender(corpoValido())
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.vendedor").value("Selecione um vendedor ativo cadastrado."));
    }
}
