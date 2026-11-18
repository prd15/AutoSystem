package br.com.autosystem.reserva;

import br.com.autosystem.IntegracaoTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// O que a reserva muda nas rotas de veiculo e de venda: "reservado" nao se poe a mao (422, como o
// "vendido"), reserva ativa segura status e exclusao do veiculo (409), e o veiculo reservado so vai
// para o cliente da reserva (outro cliente 409), com a venda convertendo a reserva.
@AutoConfigureMockMvc(addFilters = false)
class ReservaVeiculoVendaContratoTest extends IntegracaoTest {

    private static final String RESERVADO_SO_PELA_RESERVA =
            "Um veículo só pode ficar reservado pelo registro de uma reserva.";

    @Autowired
    MockMvc mockMvc;
    @Autowired
    Clock clock;

    private LocalDate hoje;
    private Long veiculo;
    private Long cliente;
    private Long outroCliente;
    private Long patricia;

    @BeforeEach
    void seed() {
        hoje = LocalDate.now(clock);
        veiculo = jdbc.queryForObject("""
                INSERT INTO veiculos (marca, modelo, ano, cor, quilometragem, preco, placa, status)
                VALUES ('Honda', 'Civic', 2022, 'Prata', 1000, 100000.00, 'RES1A11', 'disponivel') RETURNING id""",
                Long.class);
        cliente = cliente("Marina Alves Ribeiro", "52998224725");
        outroCliente = cliente("Rodrigo Pacheco Lima", "16899535009");
        patricia = vendedorAtivo("Patrícia Gomes");
    }

    // ---- veiculo ----

    @Test
    void cadastrarVeiculoComoReservado_retorna422() throws Exception {
        mockMvc.perform(post("/api/veiculos").contentType(MediaType.APPLICATION_JSON).content(veiculoJson("reservado", "")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.status").value(RESERVADO_SO_PELA_RESERVA));
    }

    @Test
    void putParaReservadoSemReserva_retorna422_eMantemDisponivel() throws Exception {
        editar("reservado")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.status").value(RESERVADO_SO_PELA_RESERVA));

        assertThat(statusDoVeiculo()).isEqualTo("disponivel");
    }

    // O formulario reenvia o status ao editar preco ou cor de um carro reservado: manter vale.
    @Test
    void putMantendoReservado_comReservaAtiva_retorna200() throws Exception {
        reservar(cliente);

        mockMvc.perform(put("/api/veiculos/{id}", veiculo).contentType(MediaType.APPLICATION_JSON)
                        .content(veiculoJson("reservado", "RES1A11").replace("100000.00", "98000.00")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("reservado"))
                .andExpect(jsonPath("$.preco").value(98000.00));
    }

    @Test
    void putTirandoDoReservado_comReservaAtiva_retorna409() throws Exception {
        reservar(cliente);

        editar("disponivel")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro")
                        .value("Este veículo tem uma reserva ativa. Cancele a reserva antes de mudar o status."));
        assertThat(statusDoVeiculo()).isEqualTo("reservado");
    }

    @Test
    void excluirVeiculo_comReservaAtiva_retorna409() throws Exception {
        reservar(cliente);

        mockMvc.perform(delete("/api/veiculos/{id}", veiculo))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").value("Este veículo tem uma reserva ativa. Cancele a reserva antes de excluir."));
    }

    // Cancelada, a reserva vira historico e sai junto com o veiculo (ON DELETE CASCADE).
    @Test
    void excluirVeiculo_comReservaCancelada_retorna204_eLevaOHistorico() throws Exception {
        Long reserva = reservar(cliente);
        mockMvc.perform(post("/api/reservas/{id}/cancelar", reserva)).andExpect(status().isOk());

        mockMvc.perform(delete("/api/veiculos/{id}", veiculo)).andExpect(status().isNoContent());

        assertThat(jdbc.queryForObject("SELECT count(*) FROM reservas", Integer.class)).isZero();
    }

    // ---- venda ----

    @Test
    void venderReservadoParaOutroCliente_retorna409_eNadaMuda() throws Exception {
        Long reserva = reservar(cliente);

        String mensagem = "Este veículo está reservado para outro cliente até "
                + hoje.plusDays(7).format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) + ".";
        vender(outroCliente)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").value(mensagem))
                .andExpect(jsonPath("$.campos.cliente_id").value(mensagem));

        assertThat(statusDoVeiculo()).isEqualTo("reservado");
        assertThat(statusDaReserva(reserva)).isEqualTo("ativa");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM vendas", Integer.class)).isZero();
    }

    @Test
    void venderReservadoParaClienteNovo_retorna409() throws Exception {
        reservar(cliente);

        mockMvc.perform(post("/api/vendas").contentType(MediaType.APPLICATION_JSON).content("""
                        {"veiculo_id":%d,"cliente":{"nome":"Cliente Novo","cpf":"11144477735","telefone":"34999990000"},
                         "vendedor_id":%d,"valor_venda":100000.00,"data_venda":"%s","forma_pagamento":"avista"}"""
                        .formatted(veiculo, patricia, hoje)))
                .andExpect(status().isConflict());

        assertThat(jdbc.queryForObject("SELECT count(*) FROM clientes", Integer.class)).isEqualTo(2);
    }

    @Test
    void venderReservadoParaOClienteDaReserva_retorna201_eConverteAReserva() throws Exception {
        Long reserva = reservar(cliente);

        vender(cliente)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.venda.cliente.id").value(cliente));

        assertThat(statusDoVeiculo()).isEqualTo("vendido");
        assertThat(statusDaReserva(reserva)).isEqualTo("convertida");
        mockMvc.perform(post("/api/reservas/{id}/cancelar", reserva))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").value("Esta reserva já virou venda e não pode ser cancelada."));
    }

    // A venda com financiamento novo passa pela mesma regra.
    @Test
    void venderReservadoComFinanciamentoNovoParaOutroCliente_retorna409() throws Exception {
        reservar(cliente);

        mockMvc.perform(post("/api/vendas/com-financiamento").contentType(MediaType.APPLICATION_JSON).content("""
                        {"veiculo_id":%d,"cliente_id":%d,"vendedor_id":%d,"valor_venda":100000.00,
                         "data_venda":"%s","financiamento":{"banco_id":%d,"valor_veiculo":100000.00,
                         "entrada":20000.00,"parcelas":48,"taxa_mensal":0.0189,"inicio":"%s"}}"""
                        .formatted(veiculo, outroCliente, patricia, hoje, bancoParceiro(), hoje.plusDays(10))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").exists());

        assertThat(jdbc.queryForObject("SELECT count(*) FROM financiamentos", Integer.class)).isZero();
    }

    // Reserva vencida nao segura mais o carro: a venda para outro cliente passa e a reserva fica expirada.
    @Test
    void venderComReservaVencida_paraOutroCliente_retorna201_eExpiraAReserva() throws Exception {
        jdbc.update("UPDATE veiculos SET status = 'reservado' WHERE id = ?", veiculo);
        Long vencida = jdbc.queryForObject("""
                INSERT INTO reservas (veiculo_id, cliente_id, vendedor_id, valor_sinal, valida_ate, status)
                VALUES (?, ?, ?, 1000.00, ?, 'ativa') RETURNING id""",
                Long.class, veiculo, cliente, patricia, hoje.minusDays(1));

        vender(outroCliente).andExpect(status().isCreated());

        assertThat(statusDaReserva(vencida)).isEqualTo("expirada");
        assertThat(statusDoVeiculo()).isEqualTo("vendido");
    }

    // ---- leituras de veiculo conferem a expiracao, sem esperar a rotina diaria ----

    @Test
    void listarVeiculos_comReservaVencida_mostraDisponivel_eExpiraAReserva() throws Exception {
        Long vencida = reservaVencida();

        mockMvc.perform(get("/api/veiculos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens[?(@.id == %d)].status".formatted(veiculo)).value("disponivel"))
                .andExpect(jsonPath("$.resumo.por_status.reservado").value(0));

        assertThat(statusDaReserva(vencida)).isEqualTo("expirada");
        assertThat(statusDoVeiculo()).isEqualTo("disponivel");
    }

    @Test
    void buscarVeiculo_comReservaVencida_mostraDisponivel() throws Exception {
        Long vencida = reservaVencida();

        mockMvc.perform(get("/api/veiculos/{id}", veiculo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("disponivel"));

        assertThat(statusDaReserva(vencida)).isEqualTo("expirada");
    }

    @Test
    void vendaveis_comReservaVencida_mostraDisponivel() throws Exception {
        reservaVencida();

        mockMvc.perform(get("/api/veiculos/vendaveis"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == %d)].status".formatted(veiculo)).value("disponivel"));
    }

    @Test
    void indicadores_comReservaVencida_naoContamComoReservado() throws Exception {
        reservaVencida();

        mockMvc.perform(get("/api/indicadores"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservados").value(0));
    }

    // Reserva valendo continua segurando o carro nas leituras.
    @Test
    void listarVeiculos_comReservaValendo_continuaReservado() throws Exception {
        Long reserva = reservar(cliente);

        mockMvc.perform(get("/api/veiculos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens[?(@.id == %d)].status".formatted(veiculo)).value("reservado"))
                .andExpect(jsonPath("$.resumo.por_status.reservado").value(1));

        assertThat(statusDaReserva(reserva)).isEqualTo("ativa");
    }

    // A venda devolve os indicadores na mesma transacao: ela nao pode expirar reservas de outros carros,
    // senao travaria as linhas deles no meio da venda (risco de deadlock com uma leitura do Estoque).
    @Test
    void venda_naoExpiraReservaVencidaDeOutroVeiculo() throws Exception {
        Long outroVeiculo = jdbc.queryForObject("""
                INSERT INTO veiculos (marca, modelo, ano, cor, quilometragem, preco, placa, status)
                VALUES ('Fiat', 'Argo', 2021, 'Branco', 2000, 70000.00, 'RES2B22', 'reservado') RETURNING id""",
                Long.class);
        Long vencida = jdbc.queryForObject("""
                INSERT INTO reservas (veiculo_id, cliente_id, vendedor_id, valor_sinal, valida_ate, status)
                VALUES (?, ?, ?, 1000.00, ?, 'ativa') RETURNING id""",
                Long.class, outroVeiculo, outroCliente, patricia, hoje.minusDays(1));

        vender(cliente).andExpect(status().isCreated());

        assertThat(statusDaReserva(vencida)).isEqualTo("ativa");
    }

    // ---- apoio ----

    private Long reservaVencida() {
        jdbc.update("UPDATE veiculos SET status = 'reservado' WHERE id = ?", veiculo);
        return jdbc.queryForObject("""
                INSERT INTO reservas (veiculo_id, cliente_id, vendedor_id, valor_sinal, valida_ate, status)
                VALUES (?, ?, ?, 1000.00, ?, 'ativa') RETURNING id""",
                Long.class, veiculo, cliente, patricia, hoje.minusDays(1));
    }

    private Long reservar(Long clienteId) throws Exception {
        String json = mockMvc.perform(post("/api/reservas").contentType(MediaType.APPLICATION_JSON).content("""
                        {"veiculo_id":%d,"cliente_id":%d,"vendedor_id":%d,"valor_sinal":1000.00}"""
                        .formatted(veiculo, clienteId, patricia)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return Long.valueOf(json.replaceAll("^\\{\"id\":(\\d+).*$", "$1"));
    }

    private ResultActions vender(Long clienteId) throws Exception {
        return mockMvc.perform(post("/api/vendas").contentType(MediaType.APPLICATION_JSON).content("""
                {"veiculo_id":%d,"cliente_id":%d,"vendedor_id":%d,"valor_venda":100000.00,
                 "data_venda":"%s","forma_pagamento":"avista"}""".formatted(veiculo, clienteId, patricia, hoje)));
    }

    private ResultActions editar(String status) throws Exception {
        return mockMvc.perform(put("/api/veiculos/{id}", veiculo).contentType(MediaType.APPLICATION_JSON)
                .content(veiculoJson(status, "RES1A11")));
    }

    private static String veiculoJson(String status, String placa) {
        return """
                {"marca":"Honda","modelo":"Civic","ano":2022,"cor":"Prata","quilometragem":1000,
                 "preco":100000.00,"placa":"%s","status":"%s"}""".formatted(placa, status);
    }

    private Long cliente(String nome, String cpf) {
        return jdbc.queryForObject("""
                INSERT INTO clientes (nome, cpf, telefone) VALUES (?, ?, '34999990000') RETURNING id""",
                Long.class, nome, cpf);
    }

    private String statusDoVeiculo() {
        return jdbc.queryForObject("SELECT status FROM veiculos WHERE id = ?", String.class, veiculo);
    }

    private String statusDaReserva(Long id) {
        return jdbc.queryForObject("SELECT status FROM reservas WHERE id = ?", String.class, id);
    }
}
