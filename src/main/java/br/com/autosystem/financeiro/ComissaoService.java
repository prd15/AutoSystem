package br.com.autosystem.financeiro;

import br.com.autosystem.commons.exception.ValidacaoException;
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

    // Espelha store.comissoes, mas agrupa pelo vendedor_id e não pelo nome: dois vendedores com o
    // mesmo nome são duas pessoas, com comissões separadas. Sem vendedor vai para o grupo "—". Mantém
    // a ordem da listagem e ordena por comissão gerada desc (sort estável nos empates).
    static List<ComissaoVendedorResponse> agrupar(List<LancamentoResponse> itens, Map<Long, BigDecimal> valorVenda) {
        Map<Long, Acumulado> porVendedor = new LinkedHashMap<>();
        for (LancamentoResponse l : itens) {
            porVendedor.computeIfAbsent(l.vendedorId(),
                            id -> new Acumulado(id, l.vendedor() != null ? l.vendedor() : SEM_VENDEDOR))
                    .somar(l, valorVenda);
        }
        return porVendedor.values().stream()
                .map(Acumulado::resposta)
                .sorted(Comparator.comparing(ComissaoVendedorResponse::gerada).reversed())
                .toList();
    }

    private static final String SQL_PENDENTES_DO_VENDEDOR = """
            SELECT l.id
            FROM lancamentos l
            WHERE l.categoria = 'comissao' AND l.status = 'pendente' AND l.vendedor_id = :vendedorId
            FOR UPDATE
            """;

    // Quem tem comissão (paga ou não) com este nome: resolve o pedido antigo, só com o nome.
    private static final String SQL_VENDEDORES_COM_O_NOME = """
            SELECT DISTINCT l.vendedor_id
            FROM lancamentos l
            JOIN funcionarios f ON f.id = l.vendedor_id
            WHERE l.categoria = 'comissao' AND f.nome = :nome
            """;

    // Quita, numa transação, todas as comissões pendentes do vendedor (store.pagarComissoes): status
    // pago, forma informada e pago_em = hoje. O FOR UPDATE trava as linhas: uma segunda chamada
    // concorrente espera e já não as encontra pendentes, então nada é pago (nem somado) duas vezes.
    @Transactional
    public PagarComissoesResponse pagar(Long vendedorId, String nome, FormaPagamento forma) {
        Long vendedor = vendedorId != null ? vendedorId : vendedorPeloNome(nome);
        if (vendedor == null) {
            return new PagarComissoesResponse(ZERO);   // nome sem nenhuma comissão: nada a pagar
        }
        List<Long> ids = jdbcClient.sql(SQL_PENDENTES_DO_VENDEDOR)
                .param("vendedorId", vendedor)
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

    // Pedido só com o nome (front anterior ao vendedor_id): vale quando o nome é de um vendedor só.
    private Long vendedorPeloNome(String nome) {
        if (nome == null || nome.isBlank()) {
            throw new ValidacaoException("vendedor", "Informe o vendedor.");
        }
        List<Long> vendedores = jdbcClient.sql(SQL_VENDEDORES_COM_O_NOME)
                .param("nome", nome.trim())
                .query(Long.class)
                .list();
        if (vendedores.size() > 1) {
            throw new ValidacaoException("vendedor",
                    "Há mais de um vendedor com este nome. Informe o vendedor_id de quem vai receber.");
        }
        return vendedores.isEmpty() ? null : vendedores.get(0);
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
        private final Long vendedorId;
        private final String vendedor;
        private long vendas;
        private BigDecimal faturamento = ZERO;
        private BigDecimal gerada = ZERO;
        private BigDecimal paga = ZERO;
        private BigDecimal pendente = ZERO;
        private final List<LancamentoResponse> itens = new ArrayList<>();

        Acumulado(Long vendedorId, String vendedor) {
            this.vendedorId = vendedorId;
            this.vendedor = vendedor;
        }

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

        ComissaoVendedorResponse resposta() {
            return new ComissaoVendedorResponse(vendedorId, vendedor, vendas, faturamento, gerada, paga, pendente,
                    List.copyOf(itens));
        }
    }
}
