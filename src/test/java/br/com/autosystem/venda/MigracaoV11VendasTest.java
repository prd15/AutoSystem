package br.com.autosystem.venda;

import br.com.autosystem.IntegracaoTest;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import javax.sql.DataSource;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Item BANCO do card D1: a V11 migra o vendedor das vendas existentes do texto livre para o vinculo
// (vendedor_id) antes de apagar a coluna de texto. Roda as migrations num schema proprio, ate a V10,
// semeia vendas no formato antigo e aplica a V11 por cima, como aconteceria numa base ja em uso.
class MigracaoV11VendasTest extends IntegracaoTest {

    private static final String SCHEMA = "migracao_v11";

    @Autowired
    DataSource dataSource;

    @AfterEach
    void apagarSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    private Flyway flyway(String alvo) {
        return Flyway.configure()
                .dataSource(dataSource)
                .schemas(SCHEMA)
                .locations("classpath:db/migration")
                .target(alvo)
                .load();
    }

    private void vendaAntiga(String placa, String vendedor) {
        jdbc.update("""
                INSERT INTO migracao_v11.veiculos (marca, modelo, ano, cor, quilometragem, preco, placa, status)
                VALUES ('Honda', 'Civic', 2022, 'Prata', 1000, 100000.00, ?, 'vendido')""", placa);
        jdbc.update("""
                INSERT INTO migracao_v11.vendas (veiculo_id, cliente_id, vendedor, valor_venda, data_venda)
                SELECT v.id, c.id, ?, 95000.00, DATE '2026-09-10'
                FROM migracao_v11.veiculos v, migracao_v11.clientes c WHERE v.placa = ?""", vendedor, placa);
    }

    private void antesDaV11() {
        flyway("10").migrate();
        jdbc.update("""
                INSERT INTO migracao_v11.clientes (nome, cpf, telefone)
                VALUES ('Cliente X', '52998224725', '34999990000')""");
        jdbc.update("""
                INSERT INTO migracao_v11.funcionarios (nome, cpf, telefone, cargo, comissao, status, data_admissao)
                VALUES ('Patrícia Gomes', '12345678910', '34999990000', 'vendedor', 1.50, 'ativo', DATE '2025-01-01'),
                       ('Alan Ferreira',  '23456789021', '34999990000', 'vendedor', 1.80, 'ativo', DATE '2025-01-01')""");
    }

    @Test
    void v11_vinculaPeloNome_ignorandoCaixaEEspacos_eApagaATextoLivre() {
        antesDaV11();
        vendaAntiga("AAA0001", "Patrícia Gomes");
        vendaAntiga("AAA0002", "  alan ferreira ");

        flyway("11").migrate();

        List<Map<String, Object>> vendas = jdbc.queryForList("""
                SELECT f.nome, v.forma_pagamento, v.financiamento_id, v.consorcio_id
                FROM migracao_v11.vendas v JOIN migracao_v11.funcionarios f ON f.id = v.vendedor_id
                ORDER BY v.id""");
        assertThat(vendas).extracting(m -> m.get("nome")).containsExactly("Patrícia Gomes", "Alan Ferreira");
        // Venda antiga entra como a vista, sem contrato nem cota.
        assertThat(vendas).allSatisfy(m -> {
            assertThat(m.get("forma_pagamento")).isEqualTo("avista");
            assertThat(m.get("financiamento_id")).isNull();
            assertThat(m.get("consorcio_id")).isNull();
        });
        Integer colunaTexto = jdbc.queryForObject("""
                SELECT count(*) FROM information_schema.columns
                WHERE table_schema = 'migracao_v11' AND table_name = 'vendas' AND column_name = 'vendedor'""",
                Integer.class);
        assertThat(colunaTexto).isZero();
    }

    // Sem funcionario correspondente, a migration para em vez de apagar o nome em silencio.
    @Test
    void v11_vendaSemFuncionarioCorrespondente_naoMigraEListaAVenda() {
        antesDaV11();
        vendaAntiga("AAA0001", "Fulano Que Saiu");

        assertThatThrownBy(() -> flyway("11").migrate())
                .isInstanceOf(FlywayException.class)
                .hasMessageContaining("Fulano Que Saiu");

        Integer colunaTexto = jdbc.queryForObject("""
                SELECT count(*) FROM information_schema.columns
                WHERE table_schema = 'migracao_v11' AND table_name = 'vendas' AND column_name = 'vendedor'""",
                Integer.class);
        assertThat(colunaTexto).isEqualTo(1);
    }

    // Homonimos: o nome nao diz de qual dos dois e a venda, entao tambem nao migra.
    @Test
    void v11_nomeDeHomonimos_naoMigra() {
        antesDaV11();
        jdbc.update("""
                INSERT INTO migracao_v11.funcionarios (nome, cpf, telefone, cargo, comissao, status, data_admissao)
                VALUES ('Alan Ferreira', '34567890132', '34999990000', 'vendedor', 1.50, 'ativo', DATE '2025-01-01')""");
        vendaAntiga("AAA0001", "Alan Ferreira");

        assertThatThrownBy(() -> flyway("11").migrate())
                .isInstanceOf(FlywayException.class)
                .hasMessageContaining("Alan Ferreira");
    }
}
