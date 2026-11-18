package br.com.autosystem.financeiro;

import br.com.autosystem.commons.exception.BusinessException;
import br.com.autosystem.commons.exception.EntityNotFoundException;
import br.com.autosystem.commons.exception.ValidacaoException;
import br.com.autosystem.configuracao.ConfiguracaoService;
import br.com.autosystem.financeiro.dto.LancamentoRequest;
import br.com.autosystem.financeiro.dto.LancamentoResponse;
import br.com.autosystem.funcionario.FuncionarioRepository;
import br.com.autosystem.veiculo.VeiculoRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class LancamentoService {

    private static final BigDecimal CEM = new BigDecimal("100");
    private static final int TAMANHO_DESCRICAO = 200;

    // Protege de erro de digitacao no ano (0202, 1025) em qualquer lancamento.
    private static final LocalDate DATA_MINIMA = LocalDate.of(2000, 1, 1);

    private final LancamentoRepository repository;
    private final FuncionarioRepository funcionarioRepository;
    private final ConfiguracaoService configuracaoService;
    private final VeiculoRepository veiculoRepository;
    private final JdbcClient jdbcClient;
    private final Clock clock;

    public LancamentoService(LancamentoRepository repository, FuncionarioRepository funcionarioRepository,
                             ConfiguracaoService configuracaoService, VeiculoRepository veiculoRepository,
                             JdbcClient jdbcClient, Clock clock) {
        this.repository = repository;
        this.funcionarioRepository = funcionarioRepository;
        this.configuracaoService = configuracaoService;
        this.veiculoRepository = veiculoRepository;
        this.jdbcClient = jdbcClient;
        this.clock = clock;
    }

    private static final String SELECT_BASE = """
            SELECT l.id, l.tipo, l.categoria, l.descricao, l.valor,
                   COALESCE(l.pago_em, l.vencimento) AS data,
                   l.status, l.forma, l.venda_id, l.veiculo_id, l.vendedor_id, f.nome AS vendedor
            FROM lancamentos l
            LEFT JOIN funcionarios f ON f.id = l.vendedor_id
            """;

    // Listagem com filtros dinamicos. "data" = COALESCE(pago_em, vencimento). status 'atrasado'
    // e derivado (pendente com data < hoje). Busca casa descricao, nome do vendedor e rotulo da
    // categoria (traduzido para os valores das categorias cujo rotulo contem o termo).
    @Transactional(readOnly = true)
    public List<LancamentoResponse> listar(LocalDate de, LocalDate ate, String tipo, String categoria,
                                           String status, String busca) {
        StringBuilder sql = new StringBuilder(SELECT_BASE).append(" WHERE 1 = 1");
        Map<String, Object> params = new LinkedHashMap<>();

        if (de != null) {
            sql.append(" AND COALESCE(l.pago_em, l.vencimento) >= :de");
            params.put("de", de);
        }
        if (ate != null) {
            sql.append(" AND COALESCE(l.pago_em, l.vencimento) <= :ate");
            params.put("ate", ate);
        }
        if (preenchido(tipo)) {
            sql.append(" AND l.tipo = :tipo");
            params.put("tipo", TipoLancamento.fromValor(tipo).getValor());
        }
        if (preenchido(categoria)) {
            sql.append(" AND l.categoria = :categoria");
            params.put("categoria", CategoriaLancamento.fromValor(categoria).getValor());
        }
        if (preenchido(status)) {
            if ("atrasado".equalsIgnoreCase(status)) {
                sql.append(" AND l.status = 'pendente' AND COALESCE(l.pago_em, l.vencimento) < :hoje");
                params.put("hoje", LocalDate.now(clock));
            } else {
                sql.append(" AND l.status = :status");
                params.put("status", StatusLancamento.fromValor(status).getValor());
            }
        }
        if (preenchido(busca)) {
            String termo = busca.trim();
            List<String> categoriasCasadas = categoriasComRotulo(termo);
            sql.append(" AND (l.descricao ILIKE :busca ESCAPE '\\' OR f.nome ILIKE :busca ESCAPE '\\'");
            params.put("busca", "%" + escaparLike(termo) + "%");
            if (!categoriasCasadas.isEmpty()) {
                sql.append(" OR l.categoria IN (:cats)");
                params.put("cats", categoriasCasadas);
            }
            sql.append(")");
        }
        sql.append(" ORDER BY COALESCE(l.pago_em, l.vencimento) DESC, l.id DESC");

        var spec = jdbcClient.sql(sql.toString());
        for (Map.Entry<String, Object> e : params.entrySet()) {
            spec = spec.param(e.getKey(), e.getValue());
        }
        return spec.query((rs, n) -> new LancamentoResponse(
                rs.getLong("id"),
                TipoLancamento.fromValor(rs.getString("tipo")),
                CategoriaLancamento.fromValor(rs.getString("categoria")),
                rs.getString("descricao"),
                rs.getBigDecimal("valor"),
                rs.getObject("data", LocalDate.class),
                StatusLancamento.fromValor(rs.getString("status")),
                rs.getString("forma") == null ? null : FormaPagamento.fromValor(rs.getString("forma")),
                (Long) rs.getObject("venda_id"),
                (Long) rs.getObject("veiculo_id"),
                (Long) rs.getObject("vendedor_id"),
                rs.getString("vendedor"))).list();
    }

    @Transactional
    public LancamentoResponse criar(LancamentoRequest req) {
        validarCategoria(req);
        validarSituacaoEData(req);
        exigirVeiculoExistente(req.veiculoId());
        Lancamento l = new Lancamento();
        l.setTipo(req.tipo());
        l.setCategoria(req.categoria());
        l.setDescricao(req.descricao().trim());
        l.setValor(req.valor().setScale(2, RoundingMode.HALF_UP));
        l.setVeiculoId(req.veiculoId());
        aplicarStatusEData(l, req);
        return resposta(repository.save(l));
    }

    // Decisao do P.O. de 18/09/2026 (store.registrarVenda): toda venda gera, na mesma transacao,
    // 1 entrada paga com o valor da venda e 1 saida pendente de comissao = valor × percentual do
    // vendedor (2 casas), com vencimento no dia de pagamento das Configuracoes (o padrao, 31, e o
    // ultimo dia do mes da venda, como na decisao). Comissao que arredonda para
    // zero (vendedor com 0%) nao vira lancamento: nao ha o que pagar, e o banco exige valor > 0.
    @Transactional
    public void registrarVenda(VendaNoCaixa venda) {
        String veiculo = venda.marca() + " " + venda.modelo();

        Lancamento entrada = new Lancamento();
        entrada.setTipo(TipoLancamento.ENTRADA);
        entrada.setCategoria(CategoriaLancamento.VENDA);
        entrada.setDescricao(limitar("Venda " + veiculo));
        entrada.setValor(venda.valorVenda());
        entrada.setVencimento(venda.dataVenda());
        entrada.setPagoEm(venda.dataVenda());
        entrada.setStatus(StatusLancamento.PAGO);
        entrada.setForma(venda.forma());
        entrada.setVendaId(venda.vendaId());
        entrada.setVeiculoId(venda.veiculoId());
        repository.save(entrada);

        BigDecimal valorComissao = venda.valorVenda()
                .multiply(venda.comissaoPercentual())
                .divide(CEM, 2, RoundingMode.HALF_UP);
        if (valorComissao.signum() <= 0) {
            return;
        }
        Lancamento comissao = new Lancamento();
        comissao.setTipo(TipoLancamento.SAIDA);
        comissao.setCategoria(CategoriaLancamento.COMISSAO);
        comissao.setDescricao(limitar("Comissão " + venda.nomeVendedor() + " · " + veiculo));
        comissao.setValor(valorComissao);
        comissao.setVencimento(vencimentoDaComissao(venda.dataVenda(), configuracaoService.diaPagamentoComissao()));
        comissao.setStatus(StatusLancamento.PENDENTE);
        comissao.setVendaId(venda.vendaId());
        comissao.setVeiculoId(venda.veiculoId());
        comissao.setVendedorId(venda.vendedorId());
        repository.save(comissao);
    }

    // Card das instituicoes parceiras: o desconto da 1a parcela e custeado pela loja e vira uma saida pendente
    // "Subsidio da 1a parcela", com vencimento no dia em que o cliente pagou. O gerente quita no Fluxo de Caixa
    // quando acertar com o banco ou a administradora.
    @Transactional
    public void registrarSubsidio(SubsidioNoCaixa subsidio) {
        Lancamento saida = new Lancamento();
        saida.setTipo(TipoLancamento.SAIDA);
        saida.setCategoria(CategoriaLancamento.SUBSIDIO);
        saida.setDescricao(limitar("Subsídio da 1ª parcela · " + subsidio.origem()));
        saida.setValor(subsidio.valor());
        saida.setVencimento(subsidio.data());
        saida.setStatus(StatusLancamento.PENDENTE);
        saida.setVeiculoId(subsidio.veiculoId());
        repository.save(saida);
    }

    // Vencimento da comissao: o dia de pagamento das Configuracoes, no mes da venda (ou o ultimo dia,
    // se o mes for mais curto; 31 = sempre o ultimo dia). Venda feita depois desse dia: o mesmo dia
    // do mes seguinte, para a comissao nao nascer vencida.
    static LocalDate vencimentoDaComissao(LocalDate dataVenda, int diaDePagamento) {
        YearMonth mes = YearMonth.from(dataVenda);
        LocalDate noMes = mes.atDay(Math.min(diaDePagamento, mes.lengthOfMonth()));
        if (!noMes.isBefore(dataVenda)) {
            return noMes;
        }
        YearMonth seguinte = mes.plusMonths(1);
        return seguinte.atDay(Math.min(diaDePagamento, seguinte.lengthOfMonth()));
    }

    // descricao e VARCHAR(200); nome (100) + marca e modelo (50 cada) podem passar disso.
    private static String limitar(String descricao) {
        return descricao.length() <= TAMANHO_DESCRICAO ? descricao : descricao.substring(0, TAMANHO_DESCRICAO);
    }

    @Transactional
    public LancamentoResponse atualizar(Long id, LancamentoRequest req) {
        Lancamento l = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Lançamento não encontrado."));

        // Situacao, forma e data valem para todos, inclusive os gerados por venda: "pago" sem forma
        // passava aqui, porque a conferencia so rodava no lancamento manual.
        validarSituacaoEData(req);
        if (l.getVendaId() != null) {
            // Gerado por venda: só status, forma e data podem mudar (o resto é derivado da venda).
            aplicarStatusEData(l, req);
        } else {
            validarCategoria(req);
            exigirVeiculoExistente(req.veiculoId());
            l.setTipo(req.tipo());
            l.setCategoria(req.categoria());
            l.setDescricao(req.descricao().trim());
            l.setValor(req.valor().setScale(2, RoundingMode.HALF_UP));
            l.setVeiculoId(req.veiculoId());
            aplicarStatusEData(l, req);
        }
        return resposta(repository.save(l));
    }

    // Quitar e pagar agora: pago_em e hoje, venca quando vencer (como no pagamento de comissoes em
    // lote). Antes, um pagamento adiantado ficava com pago_em no vencimento (no futuro) e caia no
    // caixa do mes errado. Lancamento ja pago nao e quitado de novo (reescrevia data e forma).
    @Transactional
    public LancamentoResponse quitar(Long id, FormaPagamento forma) {
        Lancamento l = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Lançamento não encontrado."));
        if (l.getStatus() == StatusLancamento.PAGO) {
            throw new BusinessException("Este lançamento já está pago.");
        }
        l.setStatus(StatusLancamento.PAGO);
        l.setForma(forma);
        l.setPagoEm(LocalDate.now(clock));
        return resposta(repository.save(l));
    }

    @Transactional
    public void excluir(Long id) {
        Lancamento l = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Lançamento não encontrado."));
        if (l.getVendaId() != null) {
            throw new BusinessException(
                    "Este lançamento foi gerado por uma venda. Para removê-lo, a venda precisaria ser cancelada.");
        }
        repository.delete(l);
    }

    // Veiculo vinculado ao lancamento manual precisa existir: antes, id inexistente caia no 409
    // generico do banco ("registro duplicado ou em uso").
    private void exigirVeiculoExistente(Long veiculoId) {
        if (veiculoId != null && !veiculoRepository.existsById(veiculoId)) {
            throw new EntityNotFoundException("Veículo não encontrado.");
        }
    }

    // Regra do lancamento manual: a categoria precisa combinar com o tipo.
    private void validarCategoria(LancamentoRequest req) {
        if (!req.categoria().compativelCom(req.tipo())) {
            throw new ValidacaoException("categoria", "Categoria incompatível com o tipo do lançamento.");
        }
    }

    // Regras de todo lancamento, manual ou gerado por venda: pago tem forma e nao fica no futuro
    // (pagamento e algo que ja aconteceu); a data tem um piso contra erro de digitacao no ano.
    private void validarSituacaoEData(LancamentoRequest req) {
        if (req.status() == StatusLancamento.PAGO && req.forma() == null) {
            throw new ValidacaoException("forma", "Informe como foi pago.");
        }
        if (req.data().isBefore(DATA_MINIMA)) {
            throw new ValidacaoException("data", "A data deve ser a partir de 01/01/2000.");
        }
        if (req.status() == StatusLancamento.PAGO && req.data().isAfter(LocalDate.now(clock))) {
            throw new ValidacaoException("data", "Um lançamento pago não pode ter data futura.");
        }
    }

    // data -> vencimento (sempre) e pago_em (quando pago). forma nula quando pendente.
    private void aplicarStatusEData(Lancamento l, LancamentoRequest req) {
        l.setStatus(req.status());
        if (req.status() == StatusLancamento.PAGO) {
            l.setVencimento(req.data());
            l.setPagoEm(req.data());
            l.setForma(req.forma());
        } else {
            l.setVencimento(req.data());
            l.setPagoEm(null);
            l.setForma(null); // pendente não tem forma
        }
    }

    private LancamentoResponse resposta(Lancamento l) {
        String vendedor = l.getVendedorId() == null ? null
                : funcionarioRepository.findById(l.getVendedorId()).map(f -> f.getNome()).orElse(null);
        return LancamentoResponse.from(l, vendedor);
    }

    private List<String> categoriasComRotulo(String termo) {
        String t = termo.toLowerCase(Locale.ROOT);
        List<String> casadas = new ArrayList<>();
        for (CategoriaLancamento c : CategoriaLancamento.values()) {
            if (c.getRotulo().toLowerCase(Locale.ROOT).contains(t)) {
                casadas.add(c.getValor());
            }
        }
        return casadas;
    }

    private boolean preenchido(String s) {
        return s != null && !s.isBlank();
    }

    private String escaparLike(String termo) {
        return termo.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
