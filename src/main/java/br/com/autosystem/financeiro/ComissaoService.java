package br.com.autosystem.financeiro;

import br.com.autosystem.financeiro.dto.ComissaoVendedorResponse;
import br.com.autosystem.financeiro.dto.LancamentoResponse;
import br.com.autosystem.financeiro.dto.PagarComissoesResponse;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

// Comissões (card C2): lê os lançamentos de categoria "comissao" (gerados por venda) agrupados por
// vendedor e quita em lote as pendentes de um vendedor. A geração em si acontece na venda (D1).
@Service
public class ComissaoService {

    private static final String SEM_VENDEDOR = "—";
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private final LancamentoService lancamentoService;
    private final LancamentoRepository repository;
    private final JdbcClient jdbcClient;
    private final Clock clock;

    public ComissaoService(LancamentoService lancamentoService, LancamentoRepository repository,
                           JdbcClient jdbcClient, Clock clock) {
        this.lancamentoService = lancamentoService;
        this.repository = repository;
        this.jdbcClient = jdbcClient;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<ComissaoVendedorResponse> listar(LocalDate de, LocalDate ate) {
        // Reusa a listagem de lançamentos: mesmo filtro de período (sobre "data"), mesma ordem
        // (data desc, id desc) e mesmo formato dos itens.
        List<LancamentoResponse> itens = lancamentoService.listar(
                de, ate, null, CategoriaLancamento.COMISSAO.getValor(), null, null);
        return agrupar(itens, valoresDasVendas(itens));
    }

    // Espelha store.comissoes: agrupa pelo nome do vendedor ("—" quando o lançamento não tem
    // vendedor), na ordem da listagem, e ordena por comissão gerada desc (sort estável nos empates).
    static List<ComissaoVendedorResponse> agrupar(List<LancamentoResponse> itens, Map<Long, BigDecimal> valorVenda) {
        Map<String, Acumulado> porVendedor = new LinkedHashMap<>();
        for (LancamentoResponse l : itens) {
            String nome = l.vendedor() != null ? l.vendedor() : SEM_VENDEDOR;
            porVendedor.computeIfAbsent(nome, k -> new Acumulado()).somar(l, valorVenda);
        }
        return porVendedor.entrySet().stream()
                .map(e -> e.getValue().resposta(e.getKey()))
                .sorted(Comparator.comparing(ComissaoVendedorResponse::gerada).reversed())
                .toList();
    }

    private static final String SQL_PENDENTES_DO_VENDEDOR = """
            SELECT l.id
            FROM lancamentos l
            JOIN funcionarios f ON f.id = l.vendedor_id
            WHERE l.categoria = 'comissao' AND l.status = 'pendente' AND f.nome = :vendedor
            FOR UPDATE OF l
            """;

    // Quita, numa transação, todas as comissões pendentes do vendedor (store.pagarComissoes): status
    // pago, forma informada e pago_em = hoje. O FOR UPDATE trava as linhas: uma segunda chamada
    // concorrente espera e já não as encontra pendentes, então nada é pago (nem somado) duas vezes.
    @Transactional
    public PagarComissoesResponse pagar(String vendedor, FormaPagamento forma) {
        List<Long> ids = jdbcClient.sql(SQL_PENDENTES_DO_VENDEDOR)
                .param("vendedor", vendedor.trim())
                .query(Long.class)
                .list();

        LocalDate hoje = LocalDate.now(clock);
        BigDecimal total = ZERO;
        List<Lancamento> comissoes = repository.findAllById(ids);
        for (Lancamento l : comissoes) {
            l.setStatus(StatusLancamento.PAGO);
            l.setForma(forma);
            l.setPagoEm(hoje);
            total = total.add(l.getValor());
        }
        repository.saveAll(comissoes);
        return new PagarComissoesResponse(total);
    }

    private Map<Long, BigDecimal> valoresDasVendas(List<LancamentoResponse> itens) {
        List<Long> vendaIds = itens.stream()
                .map(LancamentoResponse::vendaId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (vendaIds.isEmpty()) {
            return Map.of();
        }
        return jdbcClient.sql("SELECT id, valor_venda FROM vendas WHERE id IN (:ids)")
                .param("ids", vendaIds)
                .query((rs, n) -> Map.entry(rs.getLong("id"), rs.getBigDecimal("valor_venda")))
                .list().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    private static final class Acumulado {
        private long vendas;
        private BigDecimal faturamento = ZERO;
        private BigDecimal gerada = ZERO;
        private BigDecimal paga = ZERO;
        private BigDecimal pendente = ZERO;
        private final List<LancamentoResponse> itens = new ArrayList<>();

        void somar(LancamentoResponse l, Map<Long, BigDecimal> valorVenda) {
            vendas++;
            if (l.vendaId() != null) {
                faturamento = faturamento.add(valorVenda.getOrDefault(l.vendaId(), ZERO));
            }
            gerada = gerada.add(l.valor());
            if (l.status() == StatusLancamento.PAGO) {
                paga = paga.add(l.valor());
            } else {
                pendente = pendente.add(l.valor());
            }
            itens.add(l);
        }

        ComissaoVendedorResponse resposta(String vendedor) {
            return new ComissaoVendedorResponse(vendedor, vendas, faturamento, gerada, paga, pendente, List.copyOf(itens));
        }
    }
}
