package br.com.autosystem.consorcio;

import br.com.autosystem.IntegracaoTest;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import javax.sql.DataSource;
import java.math.BigDecimal;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MigracaoV15PercentualTest extends IntegracaoTest {
    @Autowired DataSource dataSource;

    @Test
    void migracaoPreservaHistoricoSemInventarPercentual() {
        String schema = "migracao_v15";
        try {
            Flyway.configure().dataSource(dataSource).schemas(schema).locations("classpath:db/migration")
                    .target("14").load().migrate();
            jdbc.update("INSERT INTO migracao_v15.clientes (nome,cpf,telefone) VALUES ('QA','98765432100','34999990000')");
            jdbc.update("""
                    INSERT INTO migracao_v15.consorcios (numero_cota,cliente_id,administradora,grupo,valor_carta,
                    taxa_administracao,fundo_reserva,seguro,valor_total_plano,parcelas,valor_parcela,
                    data_adesao,status,tipo_lance,valor_lance)
                    SELECT 12345,id,'QA','GRP-2026-02',8000,17,2,0,9520,80,119,
                    DATE '2026-01-01','ativo','fixo',1999.99 FROM migracao_v15.clientes
                    """);
            Flyway.configure().dataSource(dataSource).schemas(schema).locations("classpath:db/migration")
                    .target("15").load().migrate();
            var cota = jdbc.queryForMap("SELECT * FROM migracao_v15.consorcios");
            assertThat(cota.get("percentual_lance")).isNull();
            assertThat((BigDecimal)cota.get("valor_lance")).isEqualByComparingTo("1999.99");
            assertThat((BigDecimal)cota.get("valor_carta")).isEqualByComparingTo("8000");
            assertThat((BigDecimal)cota.get("valor_total_plano")).isEqualByComparingTo("9520");
            assertThat((BigDecimal)cota.get("valor_parcela")).isEqualByComparingTo("119");
            jdbc.update("UPDATE migracao_v15.consorcios SET percentual_lance=22.50");
            assertThatThrownBy(() -> jdbc.update("UPDATE migracao_v15.consorcios SET percentual_lance=101"))
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> jdbc.update("UPDATE migracao_v15.consorcios SET tipo_lance='livre'"))
                    .isInstanceOf(DataIntegrityViolationException.class);
        } finally {
            jdbc.execute("DROP SCHEMA IF EXISTS migracao_v15 CASCADE");
        }
    }
}
