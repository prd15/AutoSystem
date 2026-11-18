package br.com.autosystem.venda;

import br.com.autosystem.IntegracaoTest;
import br.com.autosystem.commons.Fuso;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato do POST /api/vendas completo (card D1, checklist "Rotas"): cliente embutido, forma de
// pagamento com financiamento ou consorcio, caixa e comissao, envelope { venda, indicadores } e
// tudo numa transacao. Filtro de seguranca desligado (= admin: escolhe o vendedor pelo corpo); o
// escopo do vendedor logado fica no VendaEscopoVendedorContratoTest.
@AutoConfigureMockMvc(addFilters = false)
class VendaCompletaContratoTest extends IntegracaoTest {

    // A data da venda parte do "hoje" do Clock: o limite de dias retroativos vem das Configuracoes.
    private static final LocalDate HOJE = LocalDate.now(Fuso.PADRAO);
    private static final String DATA = HOJE.toString();

    @Autowired
    MockMvc mockMvc;

    private Long alan;
    private Long marina;
    private Long nivus;
    private int proximaCota = 10000;

    @BeforeEach
    void seed() {
        alan = vendedorAtivo("Alan Ferreira"); // comissao 1,50%
        marina = cliente("Marina Alves Ribeiro", "52998224725");
        nivus = veiculo("SDF4J77", "100000.00");
    }

    // ---------------------------------------------------------------- dados

    private Long cliente(String nome, String cpf) {
        return jdbc.queryForObject("INSERT INTO clientes (nome, cpf, telefone) VALUES (?, ?, '11988124471') RETURNING id",
                Long.class, nome, cpf);
    }

    private Long veiculo(String placa, String preco) {
        return jdbc.queryForObject("""
                INSERT INTO veiculos (marca, modelo, ano, cor, quilometragem, preco, placa, status)
                VALUES ('Volkswagen', 'Nivus Highline', 2022, 'Branco', 21040, ?, ?, 'disponivel') RETURNING id""",
                Long.class, new BigDecimal(preco), placa);
    }

    private Long financiamento(Long clienteId, Long veiculoId, Long vendedorId, String status) {
        return jdbc.queryForObject("""
                INSERT INTO financiamentos (cliente_id, veiculo_id, vendedor_id, banco_id, valor_veiculo, entrada,
                    valor_financiado, parcelas, taxa_mensal, valor_parcela, valor_total_financiamento, inicio, status)
                VALUES (?, ?, ?, ?, 100000.00, 20000.00, 80000.00, 48, 0.018900, 2390.00, 114720.00,
                    DATE '2026-10-05', ?) RETURNING id""",
                Long.class, clienteId, veiculoId, vendedorId, bancoParceiro(), status);
    }

    private Long consorcio(Long clienteId, String carta, String status, Long veiculoId) {
        return jdbc.queryForObject("""
                INSERT INTO consorcios (numero_cota, cliente_id, vendedor_id, administradora_id, grupo, valor_carta,
                    taxa_administracao, fundo_reserva, seguro, valor_total_plano, parcelas, valor_parcela,
                    data_adesao, vencimento_primeira_parcela, status, veiculo_id)
                VALUES (?, ?, NULL, ?, 'GRP-2026-03', ?,
                    18.00, 2.00, 0.00, 150000.00, 100, 1500.00, DATE '2026-01-10', DATE '2026-01-10', ?, ?) RETURNING id""",
                Long.class, proximaCota++, clienteId, administradoraNosGrupos(), new BigDecimal(carta), status, veiculoId);
    }

    private String corpo(Long veiculoId, String clienteJson, String valor, String forma, Long financiamentoId,
                         Long consorcioId) {
        return """
                {"veiculo_id":%d,%s,"vendedor":"Alan Ferreira","valor_venda":%s,"data_venda":"%s",
                 "forma_pagamento":"%s","financiamento_id":%s,"consorcio_id":%s}
                """.formatted(veiculoId, clienteJson, valor, DATA, forma, financiamentoId, consorcioId);
    }

    private String clienteId(Long id) {
        return "\"cliente_id\":" + id;
    }

    private static final String CLIENTE_NOVO =
            "\"cliente\":{\"nome\":\"Bruno Cardoso\",\"cpf\":\"168.995.350-09\",\"telefone\":\"(11) 99143-2280\",\"email\":\"Bruno@Email.com\"}";

    private ResultActions vender(String corpo) throws Exception {
        return mockMvc.perform(post("/api/vendas").contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private ResultActions venderAVista(Long veiculoId, String clienteJson) throws Exception {
        return vender(corpo(veiculoId, clienteJson, "100000.00", "avista", null, null));
    }

    private void nadaGravado(long clientesAntes) {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM vendas", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM lancamentos", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM clientes", Long.class)).isEqualTo(clientesAntes);
        assertThat(jdbc.queryForObject("SELECT status FROM veiculos WHERE id = ?", String.class, nivus))
                .isEqualTo("disponivel");
    }

    // ---------------------------------------------------------------- caminho feliz

    @Test
    void aVista_201_envelopeComVendaEIndicadores_eGravaVendaVeiculoECaixa() throws Exception {
        venderAVista(nivus, clienteId(marina))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.venda.id").isNumber())
                .andExpect(jsonPath("$.venda.data_venda").value(DATA))
                .andExpect(jsonPath("$.venda.vendedor").value("Alan Ferreira"))
                .andExpect(jsonPath("$.venda.valor_venda").value(100000.00))
                .andExpect(jsonPath("$.venda.forma_pagamento").value("avista"))
                .andExpect(jsonPath("$.venda.financiamento_id").value(nullValue()))
                .andExpect(jsonPath("$.venda.consorcio_id").value(nullValue()))
                .andExpect(jsonPath("$.venda.financiamento").value(nullValue()))
                .andExpect(jsonPath("$.venda.consorcio").value(nullValue()))
                .andExpect(jsonPath("$.venda.diferenca").value(0.00))
                .andExpect(jsonPath("$.venda.veiculo.placa").value("SDF4J77"))
                .andExpect(jsonPath("$.venda.veiculo.preco").value(100000.00))
                .andExpect(jsonPath("$.venda.cliente.nome").value("Marina Alves Ribeiro"))
                .andExpect(jsonPath("$.indicadores.veiculos_em_estoque").value(0))
                .andExpect(jsonPath("$.indicadores.faturamento_mes").isNumber());

        assertThat(jdbc.queryForObject("SELECT status FROM veiculos WHERE id = ?", String.class, nivus))
                .isEqualTo("vendido");
        Map<String, Object> venda = jdbc.queryForMap("SELECT * FROM vendas");
        assertThat(venda.get("vendedor_id")).isEqualTo(alan);
        assertThat(venda.get("forma_pagamento")).isEqualTo("avista");
    }

    // store.ts:1026-1105: entrada paga com o valor da venda (a vista = pix) e comissao pendente
    // = valor × comissao do vendedor, 2 casas, vencendo no dia de pagamento das Configuracoes: com o
    // padrao (31), o ultimo dia do mes da venda.
    @Test
    void aVista_geraEntradaPagaPixEComissaoPendenteDoVendedor() throws Exception {
        jdbc.update("UPDATE configuracoes SET dia_pagamento_comissao = 31");
        vender(corpo(nivus, clienteId(marina), "99999.99", "avista", null, null)).andExpect(status().isCreated());

        Long vendaId = jdbc.queryForObject("SELECT id FROM vendas", Long.class);
        List<Map<String, Object>> lancamentos = jdbc.queryForList("""
                SELECT tipo, categoria, descricao, valor, vencimento, pago_em, status, forma, venda_id, veiculo_id,
                       vendedor_id
                FROM lancamentos ORDER BY id""");
        assertThat(lancamentos).hasSize(2);

        Map<String, Object> entrada = lancamentos.get(0);
        assertThat(entrada).containsEntry("tipo", "entrada").containsEntry("categoria", "venda")
                .containsEntry("descricao", "Venda Volkswagen Nivus Highline").containsEntry("status", "pago")
                .containsEntry("forma", "pix").containsEntry("venda_id", vendaId).containsEntry("veiculo_id", nivus);
        assertThat((BigDecimal) entrada.get("valor")).isEqualByComparingTo("99999.99");
        assertThat(entrada.get("vencimento").toString()).isEqualTo(DATA);
        assertThat(entrada.get("pago_em").toString()).isEqualTo(DATA);
        assertThat(entrada.get("vendedor_id")).isNull();

        Map<String, Object> comissao = lancamentos.get(1);
        assertThat(comissao).containsEntry("tipo", "saida").containsEntry("categoria", "comissao")
                .containsEntry("descricao", "Comissão Alan Ferreira · Volkswagen Nivus Highline")
                .containsEntry("status", "pendente").containsEntry("venda_id", vendaId)
                .containsEntry("veiculo_id", nivus).containsEntry("vendedor_id", alan);
        assertThat((BigDecimal) comissao.get("valor")).isEqualByComparingTo("1500.00"); // 99999,99 × 1,5% = 1499,99985
        assertThat(comissao.get("vencimento").toString()).isEqualTo(YearMonth.from(HOJE).atEndOfMonth().toString());
        assertThat(comissao.get("pago_em")).isNull();
        assertThat(comissao.get("forma")).isNull();
    }

    // A comissao some da tela de Comissoes se nao vier com o vendedor por id: confere pela API.
    @Test
    void comissaoGerada_apareceEmComissoesDoVendedor() throws Exception {
        venderAVista(nivus, clienteId(marina)).andExpect(status().isCreated());

        mockMvc.perform(get("/api/comissoes").param("de", HOJE.withDayOfMonth(1).toString())
                        .param("ate", YearMonth.from(HOJE).atEndOfMonth().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].vendedor").value("Alan Ferreira"))
                .andExpect(jsonPath("$[0].vendas").value(1))
                .andExpect(jsonPath("$[0].pendente").value(1500.00));
    }

    // Vendedor com 0% nao tem comissao a pagar (e o caixa exige valor > 0): so a entrada e gravada.
    @Test
    void vendedorSemComissao_gravaSoAEntrada() throws Exception {
        jdbc.update("UPDATE funcionarios SET comissao = 0 WHERE id = ?", alan);

        venderAVista(nivus, clienteId(marina)).andExpect(status().isCreated());

        assertThat(jdbc.queryForList("SELECT categoria FROM lancamentos", String.class)).containsExactly("venda");
    }

    @Test
    void indicadoresDoEnvelope_jaContamAVendaRegistradaHoje() throws Exception {
        String hoje = LocalDate.now(Fuso.PADRAO).toString();
        String corpo = corpo(nivus, clienteId(marina), "100000.00", "avista", null, null).replace(DATA, hoje);

        vender(corpo)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.indicadores.vendas_no_mes").value(1))
                .andExpect(jsonPath("$.indicadores.faturamento_mes").value(100000.00));
    }

    // ---------------------------------------------------------------- cliente embutido

    @Test
    void clienteEmbutido_criadoNaMesmaTransacao_comAsRegrasDoCadastroDeClientes() throws Exception {
        venderAVista(nivus, CLIENTE_NOVO)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.venda.cliente.nome").value("Bruno Cardoso"));

        Map<String, Object> novo = jdbc.queryForMap("SELECT * FROM clientes WHERE nome = 'Bruno Cardoso'");
        assertThat(novo.get("cpf")).isEqualTo("16899535009");      // só dígitos, como o POST /api/clientes
        assertThat(novo.get("email")).isEqualTo("bruno@email.com"); // normalizado
        assertThat(jdbc.queryForObject("SELECT cliente_id FROM vendas", Long.class)).isEqualTo(novo.get("id"));
    }

    @Test
    void clienteEmbutidoComCpfJaCadastrado_409NoCampoCpf_eNadaGravado() throws Exception {
        String repetido = CLIENTE_NOVO.replace("168.995.350-09", "529.982.247-25");

        venderAVista(nivus, repetido)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.campos.cpf").value("Já existe um cliente com este CPF."));

        nadaGravado(1);
    }

    @Test
    void clienteEmbutidoInvalido_422ComOsCamposDoCliente() throws Exception {
        venderAVista(nivus, "\"cliente\":{\"nome\":\"\",\"cpf\":\"111.111.111-11\",\"telefone\":\"123\"}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos['cliente.nome']").exists())
                .andExpect(jsonPath("$.campos['cliente.cpf']").value("CPF inválido"))
                .andExpect(jsonPath("$.campos['cliente.telefone']").exists());
    }

    @Test
    void semClienteIdNemClienteEmbutido_422() throws Exception {
        vender(corpo(nivus, "\"cliente_id\":null", "100000.00", "avista", null, null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.cliente_id").value("O cliente é obrigatório"));
    }

    @Test
    void clienteIdEClienteEmbutidoJuntos_422() throws Exception {
        venderAVista(nivus, clienteId(marina) + "," + CLIENTE_NOVO)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.cliente_id")
                        .value("Informe o cliente cadastrado ou os dados de um cliente novo, não os dois."));
    }

    @Test
    void clienteIdInexistente_404() throws Exception {
        venderAVista(nivus, clienteId(999L))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Cliente não encontrado."));
    }

    // ---------------------------------------------------------------- regras gerais

    @Test
    void veiculoInexistente_404() throws Exception {
        venderAVista(999L, clienteId(marina))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Veículo não encontrado."));
    }

    @Test
    void veiculoJaVendido_409() throws Exception {
        venderAVista(nivus, clienteId(marina)).andExpect(status().isCreated());

        venderAVista(nivus, clienteId(marina))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").value("Este veículo já foi vendido."));
    }

    @Test
    void vendedorInativo_422() throws Exception {
        jdbc.update("UPDATE funcionarios SET status = 'inativo' WHERE id = ?", alan);

        venderAVista(nivus, clienteId(marina))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.vendedor").value("Selecione um vendedor ativo cadastrado."));
    }

    @Test
    void funcionarioQueNaoEhVendedor_422() throws Exception {
        jdbc.update("UPDATE funcionarios SET cargo = 'gerente' WHERE id = ?", alan);

        venderAVista(nivus, clienteId(marina))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.vendedor").value("Selecione um vendedor ativo cadastrado."));
    }

    @Test
    void valorZero_422() throws Exception {
        vender(corpo(nivus, clienteId(marina), "0", "avista", null, null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.valor_venda").value("O valor da venda deve ser maior que zero."));
    }

    @Test
    void dataFutura_422() throws Exception {
        String amanha = LocalDate.now(Fuso.PADRAO).plusDays(2).toString();
        vender(corpo(nivus, clienteId(marina), "100000.00", "avista", null, null).replace(DATA, amanha))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.data_venda").exists());
    }

    @Test
    void aVistaComFinanciamentoOuConsorcio_422() throws Exception {
        Long contrato = financiamento(marina, nivus, null, "aprovado");

        vender(corpo(nivus, clienteId(marina), "100000.00", "avista", contrato, null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.forma_pagamento")
                        .value("Venda à vista não deve possuir financiamento ou consórcio vinculado."));
    }

    // ---------------------------------------------------------------- financiamento existente

    @Test
    void financiamento_201_ativaContrato_herdaVendedor_eEntradaComFormaFinanciamento() throws Exception {
        Long contrato = financiamento(marina, nivus, null, "aprovado");

        vender(corpo(nivus, clienteId(marina), "100000.00", "financiamento", contrato, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.venda.forma_pagamento").value("financiamento"))
                .andExpect(jsonPath("$.venda.financiamento_id").value(contrato))
                .andExpect(jsonPath("$.venda.financiamento.id").value(contrato))
                .andExpect(jsonPath("$.venda.financiamento.status").value("aguardando_primeira_parcela"))
                .andExpect(jsonPath("$.venda.financiamento.vendedor").value("Alan Ferreira"))
                .andExpect(jsonPath("$.venda.financiamento.banco").value("Banco Parceiro"))
                .andExpect(jsonPath("$.venda.consorcio").value(nullValue()));

        Map<String, Object> f = jdbc.queryForMap("SELECT status, vendedor_id FROM financiamentos WHERE id = ?", contrato);
        assertThat(f).containsEntry("status", "aguardando_primeira_parcela").containsEntry("vendedor_id", alan);
        assertThat(jdbc.queryForObject("SELECT forma FROM lancamentos WHERE categoria = 'venda'", String.class))
                .isEqualTo("financiamento");
    }

    @Test
    void financiamento_semId_422() throws Exception {
        vender(corpo(nivus, clienteId(marina), "100000.00", "financiamento", null, null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.financiamento_id").value("Selecione o financiamento utilizado na venda."));
    }

    @Test
    void financiamento_inexistente_404() throws Exception {
        vender(corpo(nivus, clienteId(marina), "100000.00", "financiamento", 999L, null))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Financiamento não encontrado."));
    }

    @Test
    void financiamento_deOutroCliente_422() throws Exception {
        Long outro = cliente("Rodrigo Pacheco Lima", "11144477735");
        Long contrato = financiamento(outro, nivus, null, "aprovado");

        vender(corpo(nivus, clienteId(marina), "100000.00", "financiamento", contrato, null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.financiamento_id").value("O financiamento selecionado pertence a outro cliente."));
    }

    @Test
    void financiamento_comClienteEmbutido_ehSempreDeOutroCliente_eNadaGravado() throws Exception {
        Long contrato = financiamento(marina, nivus, null, "aprovado");

        vender(corpo(nivus, CLIENTE_NOVO, "100000.00", "financiamento", contrato, null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.financiamento_id").value("O financiamento selecionado pertence a outro cliente."));

        nadaGravado(1);
    }

    @Test
    void financiamento_deOutroVeiculo_422() throws Exception {
        Long outroVeiculo = veiculo("HJK2Q45", "100000.00");
        Long contrato = financiamento(marina, outroVeiculo, null, "aprovado");

        vender(corpo(nivus, clienteId(marina), "100000.00", "financiamento", contrato, null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.financiamento_id").value("O financiamento selecionado pertence a outro veículo."));
    }

    @Test
    void financiamento_deOutroVendedor_422() throws Exception {
        Long beatriz = vendedorAtivo("Beatriz Ramos");
        Long contrato = financiamento(marina, nivus, beatriz, "aprovado");

        vender(corpo(nivus, clienteId(marina), "100000.00", "financiamento", contrato, null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.financiamento_id").value("Este financiamento está vinculado a outro vendedor."));
    }

    @Test
    void financiamento_emAnalise_422() throws Exception {
        Long contrato = financiamento(marina, nivus, alan, "em_analise");

        vender(corpo(nivus, clienteId(marina), "100000.00", "financiamento", contrato, null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.financiamento_id")
                        .value("O financiamento precisa estar aprovado ou aguardando a 1ª parcela para concluir a venda."));
    }

    // O contrato existente financia o valor negociado, como na venda com financiamento novo: contrato
    // de R$ 100.000 nao paga uma venda de R$ 105.000.
    @Test
    void financiamento_comValorDiferenteDaVenda_422_eNadaGravado() throws Exception {
        Long contrato = financiamento(marina, nivus, alan, "aprovado");

        vender(corpo(nivus, clienteId(marina), "105000.00", "financiamento", contrato, null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.financiamento_id").value(
                        "O valor do veículo no financiamento (R$ 100.000,00) deve ser igual ao valor negociado na venda (R$ 105.000,00)."));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM vendas", Integer.class)).isZero();
    }

    @Test
    void financiamento_comConsorcioJunto_422() throws Exception {
        Long contrato = financiamento(marina, nivus, alan, "aguardando_primeira_parcela");
        Long cota = consorcio(marina, "150000.00", "contemplado", null);

        vender(corpo(nivus, clienteId(marina), "100000.00", "financiamento", contrato, cota))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.consorcio_id").value("Uma venda financiada não pode usar consórcio ao mesmo tempo."));
    }

    // ---------------------------------------------------------------- consorcio

    @Test
    void consorcio_201_encerraCotaComOVeiculo_eEntradaComFormaConsorcio() throws Exception {
        Long cota = consorcio(marina, "150000.00", "contemplado", null);

        vender(corpo(nivus, clienteId(marina), "100000.00", "consorcio", null, cota))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.venda.forma_pagamento").value("consorcio"))
                .andExpect(jsonPath("$.venda.consorcio_id").value(cota))
                .andExpect(jsonPath("$.venda.consorcio.status").value("encerrado"))
                .andExpect(jsonPath("$.venda.consorcio.veiculo_id").value(nivus))
                .andExpect(jsonPath("$.venda.financiamento").value(nullValue()));

        Map<String, Object> c = jdbc.queryForMap("SELECT status, veiculo_id FROM consorcios WHERE id = ?", cota);
        assertThat(c).containsEntry("status", "encerrado").containsEntry("veiculo_id", nivus);
        assertThat(jdbc.queryForObject("SELECT forma FROM lancamentos WHERE categoria = 'venda'", String.class))
                .isEqualTo("consorcio");
    }

    @Test
    void consorcio_jaVinculadoAoProprioVeiculo_ehAceito() throws Exception {
        Long cota = consorcio(marina, "150000.00", "contemplado", nivus);

        vender(corpo(nivus, clienteId(marina), "100000.00", "consorcio", null, cota)).andExpect(status().isCreated());
    }

    @Test
    void consorcio_semId_422() throws Exception {
        vender(corpo(nivus, clienteId(marina), "100000.00", "consorcio", null, null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.consorcio_id").value("Selecione a cota de consórcio utilizada na venda."));
    }

    @Test
    void consorcio_inexistente_404() throws Exception {
        vender(corpo(nivus, clienteId(marina), "100000.00", "consorcio", null, 999L))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Consórcio não encontrado."));
    }

    @Test
    void consorcio_deOutroCliente_422() throws Exception {
        Long outro = cliente("Rodrigo Pacheco Lima", "11144477735");
        Long cota = consorcio(outro, "150000.00", "contemplado", null);

        vender(corpo(nivus, clienteId(marina), "100000.00", "consorcio", null, cota))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.consorcio_id").value("A cota selecionada pertence a outro cliente."));
    }

    @Test
    void consorcio_naoContemplado_422() throws Exception {
        Long cota = consorcio(marina, "150000.00", "ativo", null);

        vender(corpo(nivus, clienteId(marina), "100000.00", "consorcio", null, cota))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.consorcio_id").value("Somente uma cota contemplada pode ser utilizada na venda."));
    }

    @Test
    void consorcio_vinculadoAOutroVeiculo_422() throws Exception {
        Long outroVeiculo = veiculo("HJK2Q45", "100000.00");
        Long cota = consorcio(marina, "150000.00", "contemplado", outroVeiculo);

        vender(corpo(nivus, clienteId(marina), "100000.00", "consorcio", null, cota))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.consorcio_id").value("Esta cota já está vinculada a outro veículo."));
    }

    // Lance embutido saiu da propria carta: o que paga o veiculo e o credito que sobrou.
    private Long consorcioComLanceEmbutido(Long clienteId, String carta, String lance) {
        Long cota = consorcio(clienteId, carta, "contemplado", null);
        jdbc.update("UPDATE consorcios SET tipo_lance = 'embutido', valor_lance = ? WHERE id = ?",
                new BigDecimal(lance), cota);
        return cota;
    }

    @Test
    void consorcio_lanceEmbutido_creditoLiquidoMenorQueOValor_422() throws Exception {
        // Carta de 120 mil cobriria os 100 mil do carro; com 30 mil de lance embutido sobram 90 mil.
        Long cota = consorcioComLanceEmbutido(marina, "120000.00", "30000.00");

        vender(corpo(nivus, clienteId(marina), "100000.00", "consorcio", null, cota))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.consorcio_id").value(
                        "O crédito disponível da carta (R$ 90.000,00, já descontado o lance embutido) é menor que o valor desta venda."));
    }

    @Test
    void consorcio_lanceEmbutido_creditoLiquidoCobreOValor_201() throws Exception {
        Long cota = consorcioComLanceEmbutido(marina, "140000.00", "40000.00");

        vender(corpo(nivus, clienteId(marina), "100000.00", "consorcio", null, cota))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.venda.consorcio.tipo_lance").value("embutido"))
                .andExpect(jsonPath("$.venda.consorcio.credito_liquido").value(100000.00))
                .andExpect(jsonPath("$.venda.consorcio.status").value("encerrado"));
    }

    // Lance livre e pago por fora: a carta continua inteira para a compra.
    @Test
    void consorcio_lanceLivre_naoReduzOCredito_201() throws Exception {
        Long cota = consorcio(marina, "100000.00", "contemplado", null);
        jdbc.update("UPDATE consorcios SET tipo_lance = 'livre', valor_lance = 30000.00 WHERE id = ?", cota);

        vender(corpo(nivus, clienteId(marina), "100000.00", "consorcio", null, cota))
                .andExpect(status().isCreated());
    }

    @Test
    void consorcio_cartaMenorQueOValor_422() throws Exception {
        Long cota = consorcio(marina, "99999.99", "contemplado", null);

        vender(corpo(nivus, clienteId(marina), "100000.00", "consorcio", null, cota))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.consorcio_id").value("O valor da carta de crédito é menor que o valor desta venda."));
    }

    @Test
    void consorcio_comFinanciamentoJunto_422() throws Exception {
        Long cota = consorcio(marina, "150000.00", "contemplado", null);
        Long contrato = financiamento(marina, nivus, alan, "aguardando_primeira_parcela");

        vender(corpo(nivus, clienteId(marina), "100000.00", "consorcio", contrato, cota))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.financiamento_id")
                        .value("Uma venda por consórcio não pode usar financiamento ao mesmo tempo."));
    }

    @Test
    void consorcio_comDesconto_422() throws Exception {
        Long cota = consorcio(marina, "150000.00", "contemplado", null);

        vender(corpo(nivus, clienteId(marina), "95000.00", "consorcio", null, cota))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.valor_venda").value("Desconto é permitido somente em vendas à vista."));
    }

    // Uma cota paga uma venda so: depois de usada ela fica encerrada e nao serve para outro carro.
    @Test
    void consorcio_jaUsadoNumaVenda_naoServeParaOutra() throws Exception {
        Long cota = consorcio(marina, "250000.00", "contemplado", null);
        vender(corpo(nivus, clienteId(marina), "100000.00", "consorcio", null, cota)).andExpect(status().isCreated());
        Long kicks = veiculo("HJK2Q45", "100000.00");

        vender(corpo(kicks, clienteId(marina), "100000.00", "consorcio", null, cota))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.consorcio_id").value("Somente uma cota contemplada pode ser utilizada na venda."));
    }

    // ---------------------------------------------------------------- GET no formato novo

    @Test
    void get_listaEDetalhe_trazemFormaEVinculos_eSoODetalheTrazOContrato() throws Exception {
        Long contrato = financiamento(marina, nivus, alan, "aguardando_primeira_parcela");
        String resp = vender(corpo(nivus, clienteId(marina), "100000.00", "financiamento", contrato, null))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long vendaId = ((Number) JsonPath.read(resp, "$.venda.id")).longValue();

        mockMvc.perform(get("/api/vendas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(vendaId))
                .andExpect(jsonPath("$[0].vendedor").value("Alan Ferreira"))
                .andExpect(jsonPath("$[0].forma_pagamento").value("financiamento"))
                .andExpect(jsonPath("$[0].financiamento_id").value(contrato))
                .andExpect(jsonPath("$[0].consorcio_id").value(nullValue()))
                .andExpect(jsonPath("$[0].financiamento").doesNotExist())
                .andExpect(jsonPath("$[0].veiculo.preco").value(100000.00))
                .andExpect(jsonPath("$[0].cliente.nome").value("Marina Alves Ribeiro"));

        mockMvc.perform(get("/api/vendas/" + vendaId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.financiamento.id").value(contrato))
                .andExpect(jsonPath("$.financiamento.cliente.nome").value("Marina Alves Ribeiro"))
                .andExpect(jsonPath("$.consorcio").value(nullValue()));
    }

    // O nome do vendedor vem do funcionario (o banco guarda so o id): renomear reflete nas vendas.
    @Test
    void get_vendedorRenomeado_apareceComONomeNovo() throws Exception {
        venderAVista(nivus, clienteId(marina)).andExpect(status().isCreated());
        jdbc.update("UPDATE funcionarios SET nome = 'Alan F. Souza' WHERE id = ?", alan);

        mockMvc.perform(get("/api/vendas")).andExpect(jsonPath("$[0].vendedor").value("Alan F. Souza"));
    }

    // O dia de pagamento das Configuracoes vale: vence nesse dia do mes da venda, ou do mes seguinte
    // se a venda ja passou dele (a comissao nao nasce vencida).
    @Test
    void comissao_venceNoDiaDePagamentoDasConfiguracoes() throws Exception {
        int dia = HOJE.getDayOfMonth() == 1 ? 1 : HOJE.getDayOfMonth() - 1;   // um dia que ja passou (ou hoje, no dia 1)
        jdbc.update("UPDATE configuracoes SET dia_pagamento_comissao = ?", dia);

        vender(corpo(nivus, clienteId(marina), "100000.00", "avista", null, null)).andExpect(status().isCreated());

        LocalDate vencimento = jdbc.queryForObject(
                "SELECT vencimento FROM lancamentos WHERE categoria = 'comissao'", LocalDate.class);
        LocalDate esperado = dia == HOJE.getDayOfMonth() ? HOJE
                : HOJE.plusMonths(1).withDayOfMonth(Math.min(dia, YearMonth.from(HOJE.plusMonths(1)).lengthOfMonth()));
        assertThat(vencimento).isEqualTo(esperado);
    }
}
