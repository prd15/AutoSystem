package br.com.autosystem.relatorio;

import br.com.autosystem.IntegracaoTest;
import br.com.autosystem.relatorio.dto.RankingVendedor;
import br.com.autosystem.relatorio.dto.RelatorioResponse;
import br.com.autosystem.relatorio.dto.VendasPorPagamento;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

// Criterio do card: com o seed de dev, o relatorio devolve os mesmos numeros que a tela calcula
// hoje a partir do seedBase do store.ts (4 vendas, 15 veiculos, 4 vendedores + 1 gerente).
class SeedRelatorioDevTest extends IntegracaoTest {

    @Autowired
    RelatorioService service;

    @BeforeEach
    void aplicarSeedDeDesenvolvimento() throws IOException {
        jdbc.execute(new ClassPathResource("db/dev/afterMigrate.sql").getContentAsString(StandardCharsets.UTF_8));
    }

    @Test
    void tudo_batemComATela() {
        RelatorioResponse r = service.relatorio(null, null);

        assertThat(r.vendas()).isEqualTo(4);
        assertThat(r.faturamento()).isEqualByComparingTo("379400.00");
        assertThat(r.ticketMedio()).isEqualByComparingTo("94850.00");
        assertThat(r.veiculosEmEstoque()).isEqualTo(11);
        assertThat(r.valorEstoque()).isEqualByComparingTo("1091800.00");
        assertThat(r.ranking())
                .extracting(RankingVendedor::nome, RankingVendedor::quantidade, l -> l.total().toPlainString())
                .containsExactly(
                        tuple("Patrícia Gomes", 2L, "226500.00"),
                        tuple("Beatriz Ramos", 1L, "101900.00"),
                        tuple("Alan Ferreira", 1L, "51000.00"),
                        tuple("Caio Monteiro", 0L, "0"));
        assertThat(r.porPagamento())
                .extracting(VendasPorPagamento::forma, VendasPorPagamento::quantidade)
                .containsExactly(tuple("avista", 2L), tuple("financiamento", 2L), tuple("consorcio", 0L));
    }

    // "30 dias" e "90 dias" da tela: de = hoje - N, sem ate.
    @Test
    void ultimos30e90Dias_batemComATela() {
        LocalDate hoje = LocalDate.now();

        RelatorioResponse trinta = service.relatorio(hoje.minusDays(30), null);
        assertThat(trinta.vendas()).isEqualTo(2);
        assertThat(trinta.faturamento()).isEqualByComparingTo("226500.00");
        assertThat(trinta.ticketMedio()).isEqualByComparingTo("113250.00");
        assertThat(trinta.porPagamento())
                .extracting(VendasPorPagamento::quantidade)
                .containsExactly(1L, 1L, 0L);

        RelatorioResponse noventa = service.relatorio(hoje.minusDays(90), null);
        assertThat(noventa.vendas()).isEqualTo(3);
        assertThat(noventa.faturamento()).isEqualByComparingTo("277500.00");
        assertThat(noventa.ranking().get(0).nome()).isEqualTo("Patrícia Gomes");
        assertThat(noventa.ranking())
                .filteredOn(l -> l.nome().equals("Beatriz Ramos"))
                .singleElement()
                .satisfies(l -> assertThat(l.quantidade()).isZero());
    }
}
