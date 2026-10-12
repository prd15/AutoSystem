package br.com.autosystem.commons;

import br.com.autosystem.IntegracaoTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contrato: as datas saem em yyyy-mm-dd (sem hora), como o front espera (ex.: dataBR faz split("-")).
@AutoConfigureMockMvc(addFilters = false)
class DataFormatoContratoTest extends IntegracaoTest {

    private static final String ISO_DATA = "\\d{4}-\\d{2}-\\d{2}";

    @Autowired
    MockMvc mockMvc;

    @Test
    void clienteCriado_temCriadoEmEmYyyyMmDd() throws Exception {
        String corpo = "{\"nome\":\"Ana Souza\",\"cpf\":\"529.982.247-25\",\"telefone\":\"(34) 99999-0000\",\"email\":\"ana@x.com\"}";
        mockMvc.perform(post("/api/clientes").contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.criado_em").value(matchesPattern(ISO_DATA)));
    }

    @Test
    void veiculoCriado_temCriadoEmEmYyyyMmDd() throws Exception {
        String corpo = "{\"marca\":\"Honda\",\"modelo\":\"Civic\",\"ano\":2022,\"cor\":\"Prata\","
                + "\"quilometragem\":1000,\"preco\":100000.00,\"placa\":\"ABC1D23\",\"status\":\"disponivel\"}";
        mockMvc.perform(post("/api/veiculos").contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.criado_em").value(matchesPattern(ISO_DATA)));
    }

    @Test
    void vendaCriada_temDataVendaECriadoEmEmYyyyMmDd() throws Exception {
        vendedorAtivo("Alan Ferreira");
        Long clienteId = jdbc.queryForObject("""
                INSERT INTO clientes (nome, cpf, telefone)
                VALUES ('Cliente da venda', '16899535009', '34999990001')
                RETURNING id""", Long.class);
        Long veiculoId = jdbc.queryForObject("""
                INSERT INTO veiculos (marca, modelo, ano, cor, quilometragem, preco, placa, status)
                VALUES ('Toyota', 'Corolla', 2022, 'Preto', 1000, 120000.00, 'DAT1A23', 'disponivel')
                RETURNING id""", Long.class);

        String corpo = """
                {"veiculo_id":%d,"cliente_id":%d,"vendedor":"Alan Ferreira",
                 "valor_venda":115000.00,"data_venda":"%s","forma_pagamento":"avista"}
                """.formatted(veiculoId, clienteId, java.time.LocalDate.now(Fuso.PADRAO));

        mockMvc.perform(post("/api/vendas").contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.venda.data_venda").value(matchesPattern(ISO_DATA)))
                .andExpect(jsonPath("$.venda.criado_em").value(matchesPattern(ISO_DATA)));
    }

    @Test
    void usuarioConsultado_temCriadoEmEAtualizadoEmEmYyyyMmDd() throws Exception {
        Long usuarioId = jdbc.queryForObject("""
                INSERT INTO usuarios (nome, email, senha, perfil, ativo)
                VALUES ('Usuario Data', 'usuario.data@autosystem.com.br', 'hash-de-teste', 'ADMIN', TRUE)
                RETURNING id""", Long.class);

        mockMvc.perform(get("/api/usuarios/" + usuarioId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.criado_em").value(matchesPattern(ISO_DATA)))
                .andExpect(jsonPath("$.atualizado_em").value(matchesPattern(ISO_DATA)));
    }

}
