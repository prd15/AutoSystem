package br.com.autosystem.relatorio;

import br.com.autosystem.relatorio.dto.RankingVendedor;
import br.com.autosystem.relatorio.dto.RelatorioResponse;
import br.com.autosystem.relatorio.dto.VendasPorPagamento;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

// Agregacoes da tela de Relatorios (relatorios-page.tsx:150-330), no padrao do IndicadorService:
// JdbcClient com SQL parametrizado, uma consulta por bloco (resumo, ranking, formas), sem N+1.
// O periodo filtra vendas.data_venda com de/ate inclusivos; parametro nulo = sem limite.
@Service
public class RelatorioService {

    private final JdbcClient jdbcClient;

    public RelatorioService(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    private static final String FILTRO_PERIODO = """
            (CAST(:de AS date) IS NULL OR v.data_venda >= CAST(:de AS date))
            AND (CAST(:ate AS date) IS NULL OR v.data_venda <= CAST(:ate AS date))""";

    private static final String SQL_RESUMO = """
            SELECT r.vendas, r.faturamento, e.veiculos_em_estoque, e.valor_estoque
            FROM (SELECT count(*) AS vendas, COALESCE(SUM(v.valor_venda), 0) AS faturamento
                  FROM vendas v WHERE %s) AS r
            CROSS JOIN (SELECT count(*) AS veiculos_em_estoque, COALESCE(SUM(preco), 0) AS valor_estoque
                        FROM veiculos WHERE status <> 'vendido') AS e
            """.formatted(FILTRO_PERIODO);

    // Todos os funcionarios de cargo vendedor (ativos ou nao, como no front), inclusive sem venda.
    // Desempate por nome, a ordem em que o front lista os funcionarios antes de ordenar por total.
    private static final String SQL_RANKING = """
            SELECT f.id, f.nome, f.comissao,
                   COUNT(v.id)                       AS quantidade,
                   COALESCE(SUM(v.valor_venda), 0)   AS total
            FROM funcionarios f
            LEFT JOIN vendas v ON v.vendedor_id = f.id AND %s
            WHERE f.cargo = 'vendedor'
            GROUP BY f.id, f.nome, f.comissao
            ORDER BY total DESC, f.nome, f.id
            """.formatted(FILTRO_PERIODO);

    // As 3 formas sempre aparecem, na ordem da tela, mesmo sem venda.
    private static final String SQL_POR_PAGAMENTO = """
            SELECT f.forma, COUNT(v.id) AS quantidade
            FROM (VALUES ('avista', 1), ('financiamento', 2), ('consorcio', 3)) AS f(forma, ordem)
            LEFT JOIN vendas v ON v.forma_pagamento = f.forma AND %s
            GROUP BY f.forma, f.ordem
            ORDER BY f.ordem
            """.formatted(FILTRO_PERIODO);

    @Transactional(readOnly = true)
    public RelatorioResponse relatorio(LocalDate de, LocalDate ate) {
        Resumo resumo = jdbcClient.sql(SQL_RESUMO)
                .param("de", de)
                .param("ate", ate)
                .query((rs, n) -> new Resumo(
                        rs.getLong("vendas"),
                        rs.getBigDecimal("faturamento"),
                        rs.getLong("veiculos_em_estoque"),
                        rs.getBigDecimal("valor_estoque")))
                .single();

        List<RankingVendedor> ranking = jdbcClient.sql(SQL_RANKING)
                .param("de", de)
                .param("ate", ate)
                .query((rs, n) -> new RankingVendedor(
                        rs.getLong("id"),
                        rs.getString("nome"),
                        rs.getLong("quantidade"),
                        rs.getBigDecimal("total"),
                        rs.getBigDecimal("comissao")))
                .list();

        List<VendasPorPagamento> porPagamento = jdbcClient.sql(SQL_POR_PAGAMENTO)
                .param("de", de)
                .param("ate", ate)
                .query((rs, n) -> new VendasPorPagamento(
                        rs.getString("forma"),
                        rs.getLong("quantidade")))
                .list();

        return new RelatorioResponse(
                resumo.vendas(),
                resumo.faturamento(),
                ticketMedio(resumo.faturamento(), resumo.vendas()),
                resumo.veiculosEmEstoque(),
                resumo.valorEstoque(),
                ranking,
                porPagamento);
    }

    // faturamento / vendas em 2 casas (HALF_UP); 0 quando nao ha venda no periodo.
    static BigDecimal ticketMedio(BigDecimal faturamento, long vendas) {
        if (vendas == 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        return faturamento.divide(BigDecimal.valueOf(vendas), 2, RoundingMode.HALF_UP);
    }

    private record Resumo(long vendas, BigDecimal faturamento, long veiculosEmEstoque, BigDecimal valorEstoque) {
    }
}
