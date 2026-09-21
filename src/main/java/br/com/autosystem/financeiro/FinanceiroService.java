package br.com.autosystem.financeiro;

import br.com.autosystem.financeiro.dto.FluxoMensalResponse;
import br.com.autosystem.financeiro.dto.ResumoFinanceiroResponse;
import br.com.autosystem.financeiro.dto.SaidaPorCategoriaResponse;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.Month;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// Agregacoes do painel financeiro (store.resumoFinanceiro/fluxoPorMes/saidasPorCategoria).
// JdbcClient (SQL parametrizado). "data" = COALESCE(pago_em, vencimento). "Hoje" vem do Clock.
@Service
public class FinanceiroService {

    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");

    private final JdbcClient jdbcClient;
    private final Clock clock;

    public FinanceiroService(JdbcClient jdbcClient, Clock clock) {
        this.jdbcClient = jdbcClient;
        this.clock = clock;
    }

    private static final String SQL_RESUMO = """
            SELECT
              COALESCE(SUM(valor) FILTER (WHERE status = 'pago' AND tipo = 'entrada' AND em_periodo), 0)  AS entradas,
              COALESCE(SUM(valor) FILTER (WHERE status = 'pago' AND tipo = 'saida'   AND em_periodo), 0)  AS saidas,
              COALESCE(SUM(valor) FILTER (WHERE status = 'pendente' AND tipo = 'entrada'), 0)             AS a_receber,
              COALESCE(SUM(valor) FILTER (WHERE status = 'pendente' AND tipo = 'saida'), 0)               AS a_pagar,
              COUNT(*)           FILTER (WHERE status = 'pendente' AND data_ref < :hoje)                  AS atrasados,
              COUNT(*)           FILTER (WHERE status = 'pendente')                                       AS pendentes,
              COALESCE(SUM(valor) FILTER (WHERE tipo = 'entrada' AND em_periodo), 0)                      AS previsto_entradas,
              COALESCE(SUM(valor) FILTER (WHERE tipo = 'saida'   AND em_periodo), 0)                      AS previsto_saidas
            FROM (
              SELECT valor, tipo, status,
                     COALESCE(pago_em, vencimento) AS data_ref,
                     (CAST(:de AS date) IS NULL OR COALESCE(pago_em, vencimento) >= :de)
                       AND (CAST(:ate AS date) IS NULL OR COALESCE(pago_em, vencimento) <= :ate) AS em_periodo
              FROM lancamentos
            ) t
            """;

    @Transactional(readOnly = true)
    public ResumoFinanceiroResponse resumo(LocalDate de, LocalDate ate) {
        return jdbcClient.sql(SQL_RESUMO)
                .param("de", de)
                .param("ate", ate)
                .param("hoje", LocalDate.now(clock))
                .query((rs, n) -> {
                    BigDecimal entradas = rs.getBigDecimal("entradas");
                    BigDecimal saidas = rs.getBigDecimal("saidas");
                    return new ResumoFinanceiroResponse(
                            entradas, saidas, entradas.subtract(saidas),
                            rs.getBigDecimal("a_receber"), rs.getBigDecimal("a_pagar"),
                            rs.getLong("atrasados"), rs.getLong("pendentes"),
                            rs.getBigDecimal("previsto_entradas"), rs.getBigDecimal("previsto_saidas"));
                })
                .single();
    }

    private static final String SQL_FLUXO_MENSAL = """
            SELECT to_char(m.mes, 'YYYY-MM')                                          AS mes,
                   COALESCE(SUM(l.valor) FILTER (WHERE l.tipo = 'entrada'), 0)        AS entradas,
                   COALESCE(SUM(l.valor) FILTER (WHERE l.tipo = 'saida'), 0)          AS saidas
            FROM generate_series(CAST(:inicio AS timestamp), CAST(:fim AS timestamp), interval '1 month') AS m(mes)
            LEFT JOIN lancamentos l
              ON date_trunc('month', COALESCE(l.pago_em, l.vencimento)) = m.mes
             AND l.status = 'pago'
            GROUP BY m.mes
            ORDER BY m.mes
            """;

    @Transactional(readOnly = true)
    public List<FluxoMensalResponse> fluxoMensal(int meses) {
        int n = meses <= 0 ? 6 : meses;
        LocalDate inicioMes = LocalDate.now(clock).withDayOfMonth(1);
        LocalDate inicio = inicioMes.minusMonths(n - 1L);

        var linhas = jdbcClient.sql(SQL_FLUXO_MENSAL)
                .param("inicio", inicio)
                .param("fim", inicioMes)
                .query((rs, r) -> new Object[]{
                        rs.getString("mes"), rs.getBigDecimal("entradas"), rs.getBigDecimal("saidas")})
                .list();

        List<FluxoMensalResponse> fluxo = new ArrayList<>(linhas.size());
        BigDecimal acumulado = BigDecimal.ZERO;
        for (Object[] linha : linhas) {
            String mes = (String) linha[0];
            BigDecimal entradas = (BigDecimal) linha[1];
            BigDecimal saidas = (BigDecimal) linha[2];
            BigDecimal saldo = entradas.subtract(saidas);
            acumulado = acumulado.add(saldo);
            fluxo.add(new FluxoMensalResponse(mes, rotuloMes(mes), entradas, saidas, saldo, acumulado));
        }
        return fluxo;
    }

    private static final String SQL_SAIDAS_POR_CATEGORIA = """
            SELECT categoria, COALESCE(SUM(valor), 0) AS valor
            FROM lancamentos
            WHERE tipo = 'saida' AND status = 'pago'
              AND (CAST(:de AS date) IS NULL OR COALESCE(pago_em, vencimento) >= :de)
              AND (CAST(:ate AS date) IS NULL OR COALESCE(pago_em, vencimento) <= :ate)
            GROUP BY categoria
            ORDER BY valor DESC, categoria
            """;

    @Transactional(readOnly = true)
    public List<SaidaPorCategoriaResponse> saidasPorCategoria(LocalDate de, LocalDate ate) {
        return jdbcClient.sql(SQL_SAIDAS_POR_CATEGORIA)
                .param("de", de)
                .param("ate", ate)
                .query((rs, n) -> new SaidaPorCategoriaResponse(
                        CategoriaLancamento.fromValor(rs.getString("categoria")),
                        rs.getBigDecimal("valor")))
                .list();
    }

    // "2026-09" -> "set" (abreviacao pt-BR sem o ponto, como no front).
    private String rotuloMes(String mes) {
        int numeroMes = Integer.parseInt(mes.substring(5, 7));
        String abrev = Month.of(numeroMes).getDisplayName(TextStyle.SHORT, PT_BR).replace(".", "");
        return abrev.toLowerCase(PT_BR);
    }
}
