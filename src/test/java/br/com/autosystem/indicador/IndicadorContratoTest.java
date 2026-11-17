package br.com.autosystem.indicador;

import br.com.autosystem.IntegracaoTest;
import br.com.autosystem.commons.RotuloMes;
import br.com.autosystem.veiculo.StatusVeiculo;
import br.com.autosystem.veiculo.Veiculo;
import br.com.autosystem.veiculo.VeiculoRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.YearMonth;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato HTTP dos indicadores: os oito numeros da visao geral em snake_case com dinheiro
// numerico, o estoque por marca e a serie do faturamento mensal ('meses' entre 1 e 36 -> 400 fora
// da faixa; cada ponto traz mes, rotulo, faturamento e vendas).
// Sem o filtro de seguranca, como nos demais *ContratoTest: a matriz de acesso fica em
// AcessoPorRotaContratoTest.
@AutoConfigureMockMvc(addFilters = false)
class IndicadorContratoTest extends IntegracaoTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    Clock clock;

    @Autowired
    VeiculoRepository veiculoRepository;

    private void veiculo(String marca, String preco, StatusVeiculo status) {
        Veiculo v = new Veiculo();
        v.setMarca(marca);
        v.setModelo("Modelo");
        v.setAno(2022);
        v.setCor("Prata");
        v.setQuilometragem(1000);
        v.setPreco(new BigDecimal(preco));
        v.setStatus(status);
        veiculoRepository.save(v);
    }

    @Test
    void indicadores_200_osOitoNumerosEmSnakeCase() throws Exception {
        veiculo("Honda", "100000.00", StatusVeiculo.DISPONIVEL);
        veiculo("Toyota", "120000.00", StatusVeiculo.RESERVADO);

        mockMvc.perform(get("/api/indicadores"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.veiculos_em_estoque").value(2))
                .andExpect(jsonPath("$.disponiveis").value(1))
                .andExpect(jsonPath("$.reservados").value(1))
                .andExpect(jsonPath("$.valor_estoque").value(220000.0))
                .andExpect(jsonPath("$.vendas_no_mes").value(0))
                .andExpect(jsonPath("$.vendas_mes_anterior").value(0))
                .andExpect(jsonPath("$.faturamento_mes").isNumber())
                .andExpect(jsonPath("$.faturamento_mes_anterior").isNumber())
                .andExpect(jsonPath("$.valorEstoque").doesNotExist());
    }

    @Test
    void estoquePorMarca_200_soNaoVendidosEmOrdemDeValor() throws Exception {
        veiculo("Honda", "100000.00", StatusVeiculo.DISPONIVEL);
        veiculo("Honda", "120000.00", StatusVeiculo.RESERVADO);
        veiculo("Fiat", "70000.00", StatusVeiculo.DISPONIVEL);
        veiculo("Toyota", "300000.00", StatusVeiculo.VENDIDO);

        mockMvc.perform(get("/api/indicadores/estoque-por-marca"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].marca").value("Honda"))
                .andExpect(jsonPath("$[0].quantidade").value(2))
                .andExpect(jsonPath("$[0].valor").value(220000.0))
                .andExpect(jsonPath("$[1].marca").value("Fiat"));
    }

    @Test
    void faturamentoMensal_mesesAcimaDe36_retorna400() throws Exception {
        mockMvc.perform(get("/api/indicadores/faturamento-mensal").param("meses", "100000"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erro").exists());
    }

    @Test
    void faturamentoMensal_mesesNegativo_retorna400() throws Exception {
        mockMvc.perform(get("/api/indicadores/faturamento-mensal").param("meses", "-5"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void faturamentoMensal_dentroDaFaixa_retorna200() throws Exception {
        mockMvc.perform(get("/api/indicadores/faturamento-mensal").param("meses", "6"))
                .andExpect(status().isOk());
    }

    @Test
    void faturamentoMensal_cadaPontoTrazRotuloDoMes() throws Exception {
        String mesAtual = YearMonth.now(clock).toString();

        mockMvc.perform(get("/api/indicadores/faturamento-mensal").param("meses", "6"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(6))
                .andExpect(jsonPath("$[5].mes").value(mesAtual))
                .andExpect(jsonPath("$[5].rotulo").value(RotuloMes.de(mesAtual)))
                .andExpect(jsonPath("$[*].rotulo", everyItem(matchesPattern("[a-z]{3}"))))
                .andExpect(jsonPath("$[0].faturamento").exists())
                .andExpect(jsonPath("$[0].vendas").exists());
    }
}
