package br.com.autosystem.financeiro;

import org.springframework.data.jpa.repository.JpaRepository;

// CRUD por id (save/findById/delete). A listagem e as agregacoes usam JdbcClient nos services,
// porque envolvem o campo derivado "data" (COALESCE de pago_em/vencimento), join de vendedor e
// filtros dinamicos.
public interface LancamentoRepository extends JpaRepository<Lancamento, Long> {
}
