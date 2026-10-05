package br.com.autosystem.commons.config;

import br.com.autosystem.IntegracaoTest;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Na aplicacao de verdade: o validador que o Spring usa nos @Valid dos controllers le o "hoje" do
// Clock da aplicacao (o comportamento da regra, com relogio fixo, esta no RelogioDaValidacaoTest).
@AutoConfigureMockMvc(addFilters = false)
class RelogioDaValidacaoIntegrationTest extends IntegracaoTest {

    @Autowired
    ValidatorFactory validatorFactory;
    @Autowired
    Clock clock;
    @Autowired
    MockMvc mockMvc;

    @Test
    void validadorDoSpring_usaOClockDaAplicacao() {
        assertThat(validatorFactory.getClockProvider().getClock()).isSameAs(clock);
    }

    @Test
    void vendaDatadaDeAmanha_422NoCampoDaData() throws Exception {
        LocalDate amanha = LocalDate.now(clock).plusDays(1);

        mockMvc.perform(post("/api/vendas").contentType(MediaType.APPLICATION_JSON).content("""
                        {"veiculo_id":1,"cliente_id":1,"vendedor":"Alan Ferreira","valor_venda":100000.00,
                         "data_venda":"%s","forma_pagamento":"avista"}""".formatted(amanha)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.campos.data_venda").value("A data da venda não pode ser futura"));
    }
}
