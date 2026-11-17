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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato das rotas de reserva (card "[BACK] Reserva de veiculo"): cadastro, regras, cancelamento,
// listagem com filtros, reserva do veiculo e expiracao na leitura. Sem filtro de seguranca (escopo
// irrestrito, como admin/gerente); o escopo do vendedor fica no ReservaEscopoVendedorContratoTest.
@AutoConfigureMockMvc(addFilters = false)
class ReservaContratoTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    ReservaService reservaService;
    // "Hoje" do mesmo Clock do servico (America/Sao_Paulo), e nao do sistema do runner (UTC).
    @Autowired
    Clock clock;

    private LocalDate hoje;
    private Long veiculo;
    private Long cliente;
    private Long patricia;

    @BeforeEach
    void seed() {
        hoje = LocalDate.now(clock);
        veiculo = veiculo("RES1A11", "disponivel", "100000.00");
        cliente = cliente("Marina Alves Ribeiro", "52998224725");
        patricia = vendedorAtivo("Patrícia Gomes");
    }

    // ---- cadastro ----

    @Test
    void criar_semValidade_usaOPrazoPadraoDe7Dias_ePassaOVeiculoParaReservado() throws Exception {
        criar(corpo(veiculo, cliente, "\"valor_sinal\":5000.00"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.status").value("ativa"))
                .andExpect(jsonPath("$.valida_ate").value(hoje.plusDays(7).toString()))
                .andExpect(jsonPath("$.dias_restantes").value(7))
                .andExpect(jsonPath("$.valor_sinal").value(5000.00))
                .andExpect(jsonPath("$.vendedor_id").value(patricia))
                .andExpect(jsonPath("$.vendedor").value("Patrícia Gomes"))
                .andExpect(jsonPath("$.veiculo.placa").value("RES1A11"))
                .andExpect(jsonPath("$.cliente.nome").value("Marina Alves Ribeiro"))
                .andExpect(jsonPath("$.criado_em").value(hoje.toString()));

        assertThat(statusDoVeiculo(veiculo)).isEqualTo("reservado");
    }

    @Test
    void criar_usaOPrazoDasConfiguracoes() throws Exception {
        jdbc.update("UPDATE configuracoes SET prazo_reserva_dias = 3");

        criar(corpo(veiculo, cliente, "\"valor_sinal\":1000.00"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.valida_ate").value(hoje.plusDays(3).toString()));
    }

    @Test
    void criar_comValidadeDentroDoPrazo_guardaAData() throws Exception {
        criar(corpo(veiculo, cliente, "\"valor_sinal\":1000.00,\"valida_ate\":\"" + hoje + "\""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.valida_ate").value(hoje.toString()))
                .andExpect(jsonPath("$.dias_restantes").value(0));
    }

    @Test
    void criar_semSinal_retorna422NoCampoValorSinal() throws Exception {
        criar(corpo(veiculo, cliente, "\"valor_sinal\":null"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.valor_sinal").value("Informe o valor do sinal."));
        assertThat(statusDoVeiculo(veiculo)).isEqualTo("disponivel");
    }

    @Test
    void criar_comSinalZeroOuNegativo_retorna422NoCampoValorSinal() throws Exception {
        for (String valor : new String[] {"0", "-10.00"}) {
            criar(corpo(veiculo, cliente, "\"valor_sinal\":" + valor))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.campos.valor_sinal").value("O sinal deve ser maior que zero."));
        }
    }

    @Test
    void criar_comSinalAcimaDoPreco_retorna422() throws Exception {
        criar(corpo(veiculo, cliente, "\"valor_sinal\":100000.01"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.valor_sinal")
                        .value("O sinal não pode passar do preço do veículo (R$ 100.000,00)."));
    }

    @Test
    void criar_comValidadeNoPassado_retorna422() throws Exception {
        criar(corpo(veiculo, cliente, "\"valor_sinal\":1000.00,\"valida_ate\":\"" + hoje.minusDays(1) + "\""))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.valida_ate").value("A validade da reserva não pode estar no passado."));
    }

    @Test
    void criar_comValidadeAlemDoPrazo_retorna422() throws Exception {
        criar(corpo(veiculo, cliente, "\"valor_sinal\":1000.00,\"valida_ate\":\"" + hoje.plusDays(8) + "\""))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.valida_ate").value("A reserva pode valer no máximo 7 dias (até "
                        + hoje.plusDays(7).format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) + ")."));
    }

    @Test
    void criar_semVeiculoNemCliente_retorna422PorCampo() throws Exception {
        criar("{\"vendedor_id\":" + patricia + ",\"valor_sinal\":1000.00}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.veiculo_id").value("O veículo é obrigatório"))
                .andExpect(jsonPath("$.campos.cliente_id").value("O cliente é obrigatório"));
    }

    @Test
    void criar_semVendedor_comoGerenteOuAdmin_retorna422() throws Exception {
        criar("{\"veiculo_id\":%d,\"cliente_id\":%d,\"valor_sinal\":1000.00}".formatted(veiculo, cliente))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.vendedor").value("O vendedor é obrigatório"));
    }

    @Test
    void criar_comVeiculoOuClienteInexistente_retorna404() throws Exception {
        criar(corpo(999999L, cliente, "\"valor_sinal\":1000.00"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Veículo não encontrado."));
        criar(corpo(veiculo, 999999L, "\"valor_sinal\":1000.00"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Cliente não encontrado."));
    }

    @Test
    void criar_segundaReservaDoMesmoVeiculo_retorna409() throws Exception {
        criar(corpo(veiculo, cliente, "\"valor_sinal\":1000.00")).andExpect(status().isCreated());
        Long outro = cliente("Rodrigo Pacheco Lima", "16899535009");

        criar(corpo(veiculo, outro, "\"valor_sinal\":1000.00"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").value("Este veículo já está reservado até "
                        + hoje.plusDays(7).format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) + "."));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM reservas", Integer.class)).isEqualTo(1);
    }

    @Test
    void criar_veiculoVendido_retorna409() throws Exception {
        Long vendido = veiculo("VEN2B22", "vendido", "50000.00");

        criar(corpo(vendido, cliente, "\"valor_sinal\":1000.00"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").value("Este veículo já foi vendido."));
    }

    // Reserva vencida nao segura mais o carro: a nova reserva expira a antiga e entra.
    @Test
    void criar_sobreReservaVencida_expiraAAntigaEReserva() throws Exception {
        Long antiga = reservaVencida(veiculo, cliente);
        Long outro = cliente("Rodrigo Pacheco Lima", "16899535009");

        criar(corpo(veiculo, outro, "\"valor_sinal\":1000.00")).andExpect(status().isCreated());

        assertThat(statusDaReserva(antiga)).isEqualTo("expirada");
        assertThat(statusDoVeiculo(veiculo)).isEqualTo("reservado");
    }

    // ---- cancelamento ----

    @Test
    void cancelar_vencida_retorna409EPersisteAExpiracao() throws Exception {
        Long id = reservaVencida(veiculo, cliente);

        mockMvc.perform(post("/api/reservas/{id}/cancelar", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").value("Esta reserva já expirou."));

        assertThat(statusDaReserva(id)).isEqualTo("expirada");
        assertThat(statusDoVeiculo(veiculo)).isEqualTo("disponivel");
    }

    @Test
    void cancelar_ativa_guardaOMotivo_eDevolveOVeiculoAoEstoque() throws Exception {
        Long id = idDaReservaCriada();

        mockMvc.perform(post("/api/reservas/{id}/cancelar", id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"  Cliente desistiu  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("cancelada"))
                .andExpect(jsonPath("$.motivo_cancelamento").value("Cliente desistiu"))
                .andExpect(jsonPath("$.dias_restantes").doesNotExist());

        assertThat(statusDoVeiculo(veiculo)).isEqualTo("disponivel");
    }

    @Test
    void cancelar_semCorpo_funciona() throws Exception {
        Long id = idDaReservaCriada();

        mockMvc.perform(post("/api/reservas/{id}/cancelar", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("cancelada"));
    }

    @Test
    void cancelar_motivoComMaisDe200Caracteres_retorna422() throws Exception {
        Long id = idDaReservaCriada();

        mockMvc.perform(post("/api/reservas/{id}/cancelar", id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"" + "x".repeat(201) + "\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.motivo").value("O motivo deve ter no máximo 200 caracteres"));
    }

    @Test
    void cancelar_duasVezes_retorna409() throws Exception {
        Long id = idDaReservaCriada();
        mockMvc.perform(post("/api/reservas/{id}/cancelar", id)).andExpect(status().isOk());

        mockMvc.perform(post("/api/reservas/{id}/cancelar", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.erro").value("Esta reserva já foi cancelada."));
    }

    @Test
    void cancelar_inexistente_retorna404() throws Exception {
        mockMvc.perform(post("/api/reservas/{id}/cancelar", 999999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Reserva não encontrada."));
    }

    // ---- listagem ----

    @Test
    void listar_filtraPorStatusVendedorEVeiculo() throws Exception {
        Long caio = vendedorAtivo("Caio Monteiro");
        Long outroVeiculo = veiculo("RES3C33", "disponivel", "80000.00");
        Long daPatricia = idDaReservaCriada();
        criar("""
                {"veiculo_id":%d,"cliente_id":%d,"vendedor_id":%d,"valor_sinal":500.00}"""
                .formatted(outroVeiculo, cliente, caio)).andExpect(status().isCreated());
        mockMvc.perform(post("/api/reservas/{id}/cancelar", daPatricia)).andExpect(status().isOk());

        mockMvc.perform(get("/api/reservas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
        mockMvc.perform(get("/api/reservas").param("status", "ativa"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].vendedor").value("Caio Monteiro"));
        mockMvc.perform(get("/api/reservas").param("vendedor_id", patricia.toString()))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("cancelada"));
        mockMvc.perform(get("/api/reservas").param("veiculo_id", outroVeiculo.toString()))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].veiculo.id").value(outroVeiculo));
    }

    @Test
    void listar_statusInvalido_retorna400() throws Exception {
        mockMvc.perform(get("/api/reservas").param("status", "pendente"))
                .andExpect(status().isBadRequest());
    }

    // Conferencia na leitura: a reserva vencida sai expirada e o veiculo volta ao estoque, sem esperar a rotina.
    @Test
    void listar_expiraAsVencidas_eDevolveOVeiculoAoEstoque() throws Exception {
        Long vencida = reservaVencida(veiculo, cliente);

        mockMvc.perform(get("/api/reservas").param("status", "expirada"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(vencida))
                .andExpect(jsonPath("$[0].dias_restantes").doesNotExist());

        assertThat(statusDaReserva(vencida)).isEqualTo("expirada");
        assertThat(statusDoVeiculo(veiculo)).isEqualTo("disponivel");
    }

    // A rotina diaria faz o mesmo para todas as vencidas, e deixa as que ainda valem como estao.
    @Test
    void rotinaDiaria_expiraSoAsVencidas() throws Exception {
        Long vencida = reservaVencida(veiculo, cliente);
        Long outroVeiculo = veiculo("RES4D44", "disponivel", "80000.00");
        criar(corpo(outroVeiculo, cliente, "\"valor_sinal\":500.00")).andExpect(status().isCreated());

        assertThat(reservaService.expirarVencidas()).isEqualTo(1);

        assertThat(statusDaReserva(vencida)).isEqualTo("expirada");
        assertThat(statusDoVeiculo(veiculo)).isEqualTo("disponivel");
        assertThat(statusDoVeiculo(outroVeiculo)).isEqualTo("reservado");
        assertThat(reservaService.expirarVencidas()).isZero();
    }

    // ---- reserva do veiculo ----

    @Test
    void reservaDoVeiculo_devolveAAtiva() throws Exception {
        Long id = idDaReservaCriada();

        mockMvc.perform(get("/api/veiculos/{id}/reserva", veiculo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.cliente.id").value(cliente))
                .andExpect(jsonPath("$.status").value("ativa"));
    }

    @Test
    void reservaDoVeiculo_semReservaAtivaOuVeiculoInexistente_retorna404() throws Exception {
        mockMvc.perform(get("/api/veiculos/{id}/reserva", veiculo))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Este veículo não tem reserva ativa."));
        mockMvc.perform(get("/api/veiculos/{id}/reserva", 999999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erro").value("Veículo não encontrado."));
    }

    @Test
    void reservaDoVeiculo_vencida_expiraNaLeitura_eRetorna404() throws Exception {
        Long vencida = reservaVencida(veiculo, cliente);

        mockMvc.perform(get("/api/veiculos/{id}/reserva", veiculo))
                .andExpect(status().isNotFound());

        assertThat(statusDaReserva(vencida)).isEqualTo("expirada");
        assertThat(statusDoVeiculo(veiculo)).isEqualTo("disponivel");
    }

    // ---- apoio ----

    private ResultActions criar(String corpo) throws Exception {
        return mockMvc.perform(post("/api/reservas").contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private String corpo(Long veiculoId, Long clienteId, String resto) {
        return "{\"veiculo_id\":%d,\"cliente_id\":%d,\"vendedor_id\":%d,%s}"
                .formatted(veiculoId, clienteId, patricia, resto);
    }

    private Long idDaReservaCriada() throws Exception {
        String json = criar(corpo(veiculo, cliente, "\"valor_sinal\":1000.00"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return Long.valueOf(json.replaceAll("^\\{\"id\":(\\d+).*$", "$1"));
    }

    // Reserva ativa que venceu ontem, com o veiculo reservado: o estado de antes da rotina rodar.
    private Long reservaVencida(Long veiculoId, Long clienteId) {
        jdbc.update("UPDATE veiculos SET status = 'reservado' WHERE id = ?", veiculoId);
        return jdbc.queryForObject("""
                INSERT INTO reservas (veiculo_id, cliente_id, vendedor_id, valor_sinal, valida_ate, status)
                VALUES (?, ?, ?, 1000.00, ?, 'ativa') RETURNING id""",
                Long.class, veiculoId, clienteId, patricia, hoje.minusDays(1));
    }

    private Long veiculo(String placa, String status, String preco) {
        return jdbc.queryForObject("""
                INSERT INTO veiculos (marca, modelo, ano, cor, quilometragem, preco, placa, status)
                VALUES ('Honda', 'Civic', 2022, 'Prata', 1000, ?::numeric, ?, ?) RETURNING id""",
                Long.class, preco, placa, status);
    }

    private Long cliente(String nome, String cpf) {
        return jdbc.queryForObject("""
                INSERT INTO clientes (nome, cpf, telefone) VALUES (?, ?, '34999990000') RETURNING id""",
                Long.class, nome, cpf);
    }

    private String statusDoVeiculo(Long id) {
        return jdbc.queryForObject("SELECT status FROM veiculos WHERE id = ?", String.class, id);
    }

    private String statusDaReserva(Long id) {
        return jdbc.queryForObject("SELECT status FROM reservas WHERE id = ?", String.class, id);
    }
}
