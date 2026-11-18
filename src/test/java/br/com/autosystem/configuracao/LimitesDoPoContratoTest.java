package br.com.autosystem.configuracao;

import br.com.autosystem.IntegracaoTest;
import br.com.autosystem.commons.Fuso;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.function.Consumer;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Card "Ajustar validacoes e lances as decisoes do P.O.": cada limite e lido das Configuracoes (valor
// inicial da V13) e o admin consegue mudar. Ponta a ponta, no Postgres real: o limite vira 422 por campo
// e, mudando a configuracao, o mesmo pedido passa (ou deixa de passar).
@AutoConfigureMockMvc(addFilters = false)
class LimitesDoPoContratoTest extends IntegracaoTest {

    private static final LocalDate HOJE = LocalDate.now(Fuso.PADRAO);

    @Autowired
    MockMvc mockMvc;
    @Autowired
    ConfiguracaoRepository configuracaoRepository;

    private Long cliente;
    private int placa;

    @BeforeEach
    void seed() {
        vendedorAtivo("Alan Ferreira");
        administradoraNosGrupos();
        cliente = jdbc.queryForObject(
                "INSERT INTO clientes (nome, cpf, telefone) VALUES ('Letícia Barbosa Faria', '98765432100', '21987710034') RETURNING id",
                Long.class);
        restaurarConfiguracao();
    }

    // configuracoes e registro unico e nao e truncada entre os testes: volta sempre aos valores da V13.
    @AfterEach
    void restaurarConfiguracao() {
        configurar(c -> {
            c.setComissaoMaxima(new BigDecimal("10.00"));
            c.setVendaDiasRetroativos(30);
            c.setVendaAcrescimoMaximo(new BigDecimal("20.00"));
            c.setPrazoPrimeiraParcela(30);
            c.setLanceFixoMinimo(new BigDecimal("20.00"));
            c.setLanceFixoMaximo(new BigDecimal("30.00"));
            c.setLanceEmbutidoMaximo(new BigDecimal("30.00"));
        });
    }

    private void configurar(Consumer<Configuracao> alteracao) {
        Configuracao c = configuracaoRepository.findTopByOrderByIdAsc().orElseThrow();
        alteracao.accept(c);
        configuracaoRepository.save(c);
    }

    private Long veiculo() {
        return jdbc.queryForObject("""
                INSERT INTO veiculos (marca, modelo, ano, cor, quilometragem, preco, placa, status)
                VALUES ('Honda', 'Civic', 2021, 'Prata', 1000, 100000.00, ?, 'disponivel') RETURNING id""",
                Long.class, "LIM" + (1000 + placa++));
    }

    // ---- valores iniciais ----

    @Test
    void valoresIniciais_sao_osDaDecisaoDoPo() throws Exception {
        mockMvc.perform(get("/api/configuracoes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comercial.comissao_maxima").value(10.00))
                .andExpect(jsonPath("$.comercial.venda_dias_retroativos").value(30))
                .andExpect(jsonPath("$.comercial.venda_acrescimo_maximo").value(20.00))
                .andExpect(jsonPath("$.financeiro.prazo_primeira_parcela").value(30))
                .andExpect(jsonPath("$.consorcio.lance_fixo_minimo").value(20.00))
                .andExpect(jsonPath("$.consorcio.lance_fixo_maximo").value(30.00))
                .andExpect(jsonPath("$.consorcio.lance_embutido_maximo").value(30.00));
    }

    @Test
    void adminAltera_osLimites_pelaTelaDeConfiguracoes() throws Exception {
        mockMvc.perform(put("/api/configuracoes").contentType(MediaType.APPLICATION_JSON).content(configuracao(
                        "\"comissao_maxima\":12.50,\"venda_dias_retroativos\":15,\"venda_acrescimo_maximo\":5.00",
                        "\"lance_fixo_minimo\":22.00,\"lance_fixo_maximo\":28.00,\"lance_embutido_maximo\":25.00")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comercial.comissao_maxima").value(12.50))
                .andExpect(jsonPath("$.comercial.venda_dias_retroativos").value(15))
                .andExpect(jsonPath("$.comercial.venda_acrescimo_maximo").value(5.00))
                .andExpect(jsonPath("$.consorcio.lance_fixo_minimo").value(22.00))
                .andExpect(jsonPath("$.consorcio.lance_fixo_maximo").value(28.00))
                .andExpect(jsonPath("$.consorcio.lance_embutido_maximo").value(25.00));
    }

    // Cliente que ainda nao envia os limites novos (front anterior) nao zera nem quebra os atuais.
    @Test
    void putSemOsLimitesNovos_mantemOsAtuais() throws Exception {
        mockMvc.perform(put("/api/configuracoes").contentType(MediaType.APPLICATION_JSON).content("""
                        {"concessionaria":{"nome":"Auto X"},
                         "comercial":{"comissao_padrao":1.50,"limite_desconto":10.00},
                         "financeiro":{"dia_pagamento_comissao":30,"prazo_primeira_parcela":30}}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comercial.comissao_maxima").value(10.00))
                .andExpect(jsonPath("$.consorcio.lance_fixo_maximo").value(30.00));
    }

    @Test
    void comissaoPadraoAcimaDoTeto_422() throws Exception {
        mockMvc.perform(put("/api/configuracoes").contentType(MediaType.APPLICATION_JSON).content(configuracao(
                        "\"comissao_maxima\":1.00", "\"lance_fixo_minimo\":20.00")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos['comercial.comissao_padrao']")
                        .value("A comissão padrão não pode passar do teto de comissão (1,00%)."));
    }

    @Test
    void lanceFixoMinimoMaiorQueOMaximo_422() throws Exception {
        mockMvc.perform(put("/api/configuracoes").contentType(MediaType.APPLICATION_JSON).content(configuracao(
                        "\"comissao_maxima\":10.00", "\"lance_fixo_minimo\":35.00,\"lance_fixo_maximo\":30.00")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos['consorcio.lance_fixo_minimo']")
                        .value("O lance fixo mínimo não pode ser maior que o máximo."));
    }

    private String configuracao(String comercial, String consorcio) {
        return """
                {"concessionaria":{"nome":"Auto X"},
                 "comercial":{"comissao_padrao":1.50,"limite_desconto":10.00,%s},
                 "financeiro":{"dia_pagamento_comissao":30,"prazo_primeira_parcela":30},
                 "consorcio":{%s}}""".formatted(comercial, consorcio);
    }

    // ---- teto de comissao do funcionario ----

    private ResultActions funcionario(String cpf, String comissao) throws Exception {
        return mockMvc.perform(post("/api/funcionarios").contentType(MediaType.APPLICATION_JSON).content("""
                {"nome":"Patricia Gomes","cpf":"%s","telefone":"(34) 99999-1001","cargo":"vendedor",
                 "comissao":%s,"status":"ativo","data_admissao":"2025-02-10"}""".formatted(cpf, comissao)));
    }

    @Test
    void comissaoDeVendedor_ateODezPorCento_ehAceita_eAcimaDisso422() throws Exception {
        funcionario("123.456.789-09", "10.00").andExpect(status().isCreated());
        funcionario("111.444.777-35", "10.01")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.comissao").value("A comissão não pode passar de 10,00%."));
    }

    @Test
    void tetoDeComissao_vemDasConfiguracoes() throws Exception {
        configurar(c -> c.setComissaoMaxima(new BigDecimal("15.00")));
        funcionario("123.456.789-09", "12.00").andExpect(status().isCreated());

        configurar(c -> c.setComissaoMaxima(new BigDecimal("3.00")));
        funcionario("111.444.777-35", "3.01")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.comissao").value("A comissão não pode passar de 3,00%."));
    }

    // Admin baixou o teto depois: quem ja tinha comissao maior continua editavel sem mudar o valor.
    @Test
    void tetoBaixadoDepois_naoPrendeOCadastroQueNaoMudouAComissao() throws Exception {
        configurar(c -> c.setComissaoMaxima(new BigDecimal("15.00")));
        funcionario("123.456.789-09", "12.00").andExpect(status().isCreated());
        Long id = jdbc.queryForObject("SELECT id FROM funcionarios WHERE cpf = '12345678909'", Long.class);
        configurar(c -> c.setComissaoMaxima(new BigDecimal("5.00")));

        String corpo = """
                {"nome":"Patricia Gomes Souza","cpf":"12345678909","telefone":"(34) 99999-1001","cargo":"vendedor",
                 "comissao":%s,"status":"ativo","data_admissao":"2025-02-10"}""";
        mockMvc.perform(put("/api/funcionarios/{id}", id).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo.formatted("12.00")))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/funcionarios/{id}", id).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo.formatted("12.50")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.comissao").value("A comissão não pode passar de 5,00%."));
    }

    // ---- datas de adesao, primeira parcela e venda ----

    private String consorcio(LocalDate adesao, String tipoLance, String valorLance) {
        return """
                {"cliente_id":%d,"vendedor":"Alan Ferreira",
                 "grupo":"GRP-2026-02","valor_carta":120000.00,"parcelas":80,"data_adesao":"%s","status":"aguardando_primeira_parcela",
                 "tipo_lance":"%s","valor_lance":%s}""".formatted(cliente, adesao, tipoLance, valorLance);
    }

    private ResultActions criarConsorcio(String corpo) throws Exception {
        return mockMvc.perform(post("/api/consorcios").contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    @Test
    void adesaoAnteriorAHoje_422_hojeEFuturo201() throws Exception {
        criarConsorcio(consorcio(HOJE.minusDays(1), "sem_lance", "null"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.data_adesao").value("A data de adesão não pode ser anterior a hoje."));
        criarConsorcio(consorcio(HOJE, "sem_lance", "null")).andExpect(status().isCreated());
        criarConsorcio(consorcio(HOJE.plusDays(3), "sem_lance", "null")).andExpect(status().isCreated());
    }

    // Cota antiga (adesao no passado) continua editavel: a regra e do cadastro.
    @Test
    void edicaoDeCotaAntiga_naoExigeAdesaoFutura() throws Exception {
        Long id = jdbc.queryForObject("""
                INSERT INTO consorcios (numero_cota, cliente_id, administradora_id, grupo, valor_carta,
                    taxa_administracao, fundo_reserva, seguro, valor_total_plano, parcelas, valor_parcela,
                    data_adesao, vencimento_primeira_parcela, status, tipo_lance)
                VALUES (12345, ?, ?, 'GRP-2026-02', 120000.00, 17.00, 2.00, 0.00,
                    142800.00, 80, 1785.00, DATE '2026-01-10', DATE '2026-01-10', 'aguardando_primeira_parcela', 'sem_lance') RETURNING id""",
                Long.class, cliente, administradoraNosGrupos());

        mockMvc.perform(put("/api/consorcios/{id}", id).contentType(MediaType.APPLICATION_JSON)
                        .content(consorcio(LocalDate.of(2026, 1, 10), "sem_lance", "null")))
                .andExpect(status().isOk());
    }

    private String financiamento(Long veiculoId, LocalDate inicio) {
        return """
                {"cliente_id":%d,"veiculo_id":%d,"banco_id":%d,"valor_veiculo":100000.00,"entrada":20000.00,
                 "valor_financiado":80000.00,"parcelas":48,"taxa_mensal":0.0189,"inicio":"%s"}"""
                .formatted(cliente, veiculoId, bancoParceiro(), inicio);
    }

    private ResultActions criarFinanciamento(String corpo) throws Exception {
        return mockMvc.perform(post("/api/financiamentos").contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    @Test
    void primeiraParcela_hojeOuAntes_422() throws Exception {
        criarFinanciamento(financiamento(veiculo(), HOJE))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.inicio").value("A data da primeira parcela deve ser depois de hoje."));
        criarFinanciamento(financiamento(veiculo(), HOJE.minusDays(5)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.inicio").value("A data da primeira parcela deve ser depois de hoje."));
        criarFinanciamento(financiamento(veiculo(), HOJE.plusDays(1))).andExpect(status().isCreated());
    }

    @Test
    void primeiraParcela_ateOPrazoDasConfiguracoes() throws Exception {
        criarFinanciamento(financiamento(veiculo(), HOJE.plusDays(30))).andExpect(status().isCreated());
        criarFinanciamento(financiamento(veiculo(), HOJE.plusDays(31)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.inicio").value("A primeira parcela deve ser em até 30 dias (até "
                        + HOJE.plusDays(30).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")) + ")."));

        configurar(c -> c.setPrazoPrimeiraParcela(60));
        criarFinanciamento(financiamento(veiculo(), HOJE.plusDays(60))).andExpect(status().isCreated());
        criarFinanciamento(financiamento(veiculo(), HOJE.plusDays(61))).andExpect(status().isUnprocessableEntity());
    }

    @Test
    void primeiraParcelaDaVendaComFinanciamento_422NoCampoDoContrato() throws Exception {
        mockMvc.perform(post("/api/vendas/com-financiamento").contentType(MediaType.APPLICATION_JSON).content("""
                        {"veiculo_id":%d,"cliente_id":%d,"vendedor":"Alan Ferreira","valor_venda":100000.00,
                         "data_venda":"%s","financiamento":{"banco_id":%d,"valor_veiculo":100000.00,"entrada":20000.00,
                         "parcelas":48,"taxa_mensal":0.0189,"inicio":"%s"}}"""
                        .formatted(veiculo(), cliente, HOJE, bancoParceiro(), HOJE.plusDays(31))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos['financiamento.inicio']").exists());
    }

    private ResultActions venda(Long veiculoId, String valor, LocalDate data) throws Exception {
        return mockMvc.perform(post("/api/vendas").contentType(MediaType.APPLICATION_JSON).content("""
                {"veiculo_id":%d,"cliente_id":%d,"vendedor":"Alan Ferreira","valor_venda":%s,"data_venda":"%s",
                 "forma_pagamento":"avista"}""".formatted(veiculoId, cliente, valor, data)));
    }

    @Test
    void venda_ateVintePorCentoAcimaDoPreco_ehAceita_eAcimaDisso422() throws Exception {
        venda(veiculo(), "120000.00", HOJE).andExpect(status().isCreated());
        venda(veiculo(), "120000.01", HOJE)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.valor_venda")
                        .value("O valor da venda pode ser no máximo 20,00% acima do preço do veículo (R$ 120.000,00)."));
    }

    @Test
    void venda_acrescimoMaximo_vemDasConfiguracoes() throws Exception {
        configurar(c -> c.setVendaAcrescimoMaximo(new BigDecimal("5.00")));
        venda(veiculo(), "105000.00", HOJE).andExpect(status().isCreated());
        venda(veiculo(), "105000.01", HOJE)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.valor_venda")
                        .value("O valor da venda pode ser no máximo 5,00% acima do preço do veículo (R$ 105.000,00)."));
    }

    @Test
    void venda_dataDeAteTrintaDiasAtras_ehAceita_eMaisAntigaQueIssoE422() throws Exception {
        venda(veiculo(), "100000.00", HOJE.minusDays(30)).andExpect(status().isCreated());
        venda(veiculo(), "100000.00", HOJE.minusDays(31))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.data_venda").value("A data da venda pode ser de no máximo 30 dias atrás (a partir de "
                        + HOJE.minusDays(30).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")) + ")."));
    }

    @Test
    void venda_diasRetroativos_vemDasConfiguracoes() throws Exception {
        configurar(c -> c.setVendaDiasRetroativos(7));
        venda(veiculo(), "100000.00", HOJE.minusDays(7)).andExpect(status().isCreated());
        venda(veiculo(), "100000.00", HOJE.minusDays(8)).andExpect(status().isUnprocessableEntity());
    }

    // ---- lance fixo (faixa) e teto do embutido ----

    @Test
    void lanceFixo_usaOPercentualDoGrupo_dentroDaFaixa() throws Exception {
        criarConsorcio(consorcio(HOJE, "fixo", "null"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.valor_lance").value(30000.00));   // 25% de 120.000
    }

    @Test
    void lanceFixo_ficaPresoAFaixaDasConfiguracoes() throws Exception {
        configurar(c -> {
            c.setLanceFixoMinimo(new BigDecimal("28.00"));
            c.setLanceFixoMaximo(new BigDecimal("30.00"));
        });
        criarConsorcio(consorcio(HOJE, "fixo", "null"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.valor_lance").value(33600.00));   // grupo 25% subiu ao minimo de 28%

        configurar(c -> {
            c.setLanceFixoMinimo(new BigDecimal("10.00"));
            c.setLanceFixoMaximo(new BigDecimal("22.00"));
        });
        criarConsorcio(consorcio(HOJE, "fixo", "null"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.valor_lance").value(26400.00));   // grupo 25% caiu ao maximo de 22%
    }

    @Test
    void grupos_mostramOsPercentuaisJaAjustadosAsConfiguracoes() throws Exception {
        configurar(c -> {
            c.setLanceFixoMinimo(new BigDecimal("26.00"));
            c.setLanceFixoMaximo(new BigDecimal("30.00"));
            c.setLanceEmbutidoMaximo(new BigDecimal("20.00"));
        });

        mockMvc.perform(get("/api/consorcios/grupos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].lance_fixo_percentual").value(26.00))
                .andExpect(jsonPath("$[0].lance_embutido_maximo").value(20.00));
    }

    @Test
    void lanceEmbutido_tetoDasConfiguracoes_valeQuandoEMenorQueODoGrupo() throws Exception {
        configurar(c -> c.setLanceEmbutidoMaximo(new BigDecimal("20.00")));

        criarConsorcio(consorcio(HOJE, "embutido", "24000.00")).andExpect(status().isCreated());
        criarConsorcio(consorcio(HOJE, "embutido", "24000.01"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.valor_lance")
                        .value("O lance embutido deste grupo é de no máximo 20,00% da carta (R$ 24.000,00)."));
    }

    // Teto das Configuracoes maior que o do grupo nao libera nada: vale o menor dos dois.
    @Test
    void lanceEmbutido_tetoDoGrupoContinuaValendo_quandoEMenorQueODasConfiguracoes() throws Exception {
        configurar(c -> c.setLanceEmbutidoMaximo(new BigDecimal("40.00")));

        criarConsorcio(consorcio(HOJE, "embutido", "36000.01"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.valor_lance")
                        .value("O lance embutido deste grupo é de no máximo 30,00% da carta (R$ 36.000,00)."));
    }
}
