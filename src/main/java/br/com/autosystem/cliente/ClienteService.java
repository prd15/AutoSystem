package br.com.autosystem.cliente;

import br.com.autosystem.cliente.dto.ClienteRequest;
import br.com.autosystem.cliente.dto.ClienteResponse;
import br.com.autosystem.commons.Fuso;
import br.com.autosystem.commons.exception.BusinessException;
import br.com.autosystem.commons.exception.EntityNotFoundException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;

@Service
public class ClienteService {

    private final ClienteRepository repository;
    private final JdbcClient jdbcClient;

    public ClienteService(ClienteRepository repository, JdbcClient jdbcClient) {
        this.repository = repository;
        this.jdbcClient = jdbcClient;
    }

    // Uma unica consulta para a listagem inteira (sem N+1): LEFT JOIN em vendas + agregacoes.
    private static final String SQL_BASE = """
            SELECT c.id, c.nome, c.cpf, c.telefone, c.email, c.criado_em,
                   COUNT(v.id)                    AS compras,
                   COALESCE(SUM(v.valor_venda), 0) AS total_gasto,
                   MAX(v.data_venda)              AS ultima_compra
            FROM clientes c
            LEFT JOIN vendas v ON v.cliente_id = c.id
            """;

    private static final RowMapper<ClienteResponse> MAPPER = (rs, n) -> new ClienteResponse(
            rs.getLong("id"),
            rs.getString("nome"),
            rs.getString("cpf"),
            rs.getString("telefone"),
            rs.getString("email"),
            Fuso.dataDe(rs.getObject("criado_em", OffsetDateTime.class).toInstant()),
            rs.getLong("compras"),
            rs.getBigDecimal("total_gasto").setScale(2, RoundingMode.HALF_UP),
            rs.getObject("ultima_compra", LocalDate.class));

    @Transactional(readOnly = true)
    public List<ClienteResponse> listar(String busca) {
        if (busca == null || busca.isBlank()) {
            return jdbcClient.sql(SQL_BASE + " GROUP BY c.id ORDER BY c.nome")
                    .query(MAPPER).list();
        }
        String termo = busca.trim();
        String termoCpf = soDigitos(termo);
        // CPF e guardado so com digitos; por isso a comparacao usa o termo sem mascara.
        // ESCAPE '\' + escaparLike: '%' e '_' digitados sao literais, nao curingas.
        return jdbcClient.sql(SQL_BASE + """
                         WHERE c.nome ILIKE :like ESCAPE '\\'
                            OR COALESCE(c.email, '') ILIKE :like ESCAPE '\\'
                            OR (:cpf <> '' AND c.cpf LIKE :likeCpf ESCAPE '\\')
                         GROUP BY c.id
                         ORDER BY c.nome
                        """)
                .param("like", "%" + escaparLike(termo) + "%")
                .param("cpf", termoCpf)
                .param("likeCpf", "%" + escaparLike(termoCpf) + "%")
                .query(MAPPER).list();
    }

    // Escapa os curingas do LIKE ('%' e '_') e o proprio '\' para tratar o termo como literal.
    private String escaparLike(String termo) {
        return termo.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    @Transactional(readOnly = true)
    public ClienteResponse buscarPorId(Long id) {
        return jdbcClient.sql(SQL_BASE + " WHERE c.id = :id GROUP BY c.id")
                .param("id", id)
                .query(MAPPER).optional()
                .orElseThrow(() -> new EntityNotFoundException("Cliente não encontrado."));
    }

    @Transactional
    public ClienteResponse cadastrar(ClienteRequest req) {
        // Cliente novo nao tem venda -> derivados triviais (0 / 0.00 / null).
        return ClienteResponse.semCompras(criar(req));
    }

    // Mesmas regras do POST /api/clientes, devolvendo a entidade: e o cadastro rapido dentro da
    // venda (card D1), que roda na transacao da venda (se ela falhar, o cliente tambem e desfeito).
    @Transactional
    public Cliente criar(ClienteRequest req) {
        String cpf = soDigitos(req.cpf());
        validarCpfDisponivel(cpf, null);

        Cliente cliente = new Cliente();
        aplicar(req, cliente, cpf);
        return repository.save(cliente);
    }

    @Transactional
    public ClienteResponse atualizar(Long id, ClienteRequest req) {
        Cliente cliente = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Cliente não encontrado."));
        String cpf = soDigitos(req.cpf());
        validarCpfDisponivel(cpf, id); // idAtual permite manter o proprio CPF

        aplicar(req, cliente, cpf);
        repository.saveAndFlush(cliente); // flush para a consulta agregada enxergar a atualizacao

        // Cliente existente pode ter vendas -> recalcula os derivados.
        return buscarPorId(id);
    }

    private void aplicar(ClienteRequest req, Cliente cliente, String cpf) {
        cliente.setNome(req.nome().trim());
        cliente.setCpf(cpf);
        cliente.setTelefone(req.telefone().trim());
        cliente.setEmail(normalizarEmail(req.email()));
    }

    private String soDigitos(String valor) {
        return valor == null ? null : valor.replaceAll("\\D", "");
    }

    private String normalizarEmail(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private void validarCpfDisponivel(String cpf, Long idAtual) {
        repository.findByCpf(cpf)
                .filter(existente -> idAtual == null || !existente.getId().equals(idAtual))
                .ifPresent(existente -> {
                    // Mesma mensagem do front (store.criarCliente) e no campo cpf.
                    String msg = "Já existe um cliente com este CPF.";
                    throw new BusinessException(msg, "cpf", msg);
                });
    }
}
