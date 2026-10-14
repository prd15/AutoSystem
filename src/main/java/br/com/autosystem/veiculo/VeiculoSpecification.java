package br.com.autosystem.veiculo;

import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// Monta o WHERE dinamico combinando os filtros opcionais do estoque
// (busca por marca/modelo/placa, status, marca exata, faixa de preco).
public final class VeiculoSpecification {

    private VeiculoSpecification() {
    }

    public static Specification<Veiculo> comFiltros(String busca, StatusVeiculo status, String marca,
                                                    BigDecimal precoMin, BigDecimal precoMax, boolean vendavel) {
        return (root, query, cb) -> {
            List<Predicate> predicados = new ArrayList<>();

            if (vendavel) {
                // Vendaveis = tudo que nao esta vendido (para a tela de registro de venda).
                predicados.add(cb.notEqual(root.get("status"), StatusVeiculo.VENDIDO));
            }

            if (busca != null && !busca.isBlank()) {
                // Escapa '%' e '_' digitados (e o '\') para que sejam literais, nao curingas.
                String like = "%" + escaparLike(busca.trim().toLowerCase(Locale.ROOT)) + "%";
                predicados.add(cb.or(
                        cb.like(cb.lower(root.get("marca")), like, '\\'),
                        cb.like(cb.lower(root.get("modelo")), like, '\\'),
                        cb.like(cb.lower(cb.coalesce(root.get("placa"), "")), like, '\\')
                ));
            }
            if (status != null) {
                predicados.add(cb.equal(root.get("status"), status));
            }
            if (marca != null && !marca.isBlank()) {
                predicados.add(cb.equal(root.get("marca"), marca.trim()));
            }
            if (precoMin != null) {
                predicados.add(cb.greaterThanOrEqualTo(root.get("preco"), precoMin));
            }
            if (precoMax != null) {
                predicados.add(cb.lessThanOrEqualTo(root.get("preco"), precoMax));
            }

            return cb.and(predicados.toArray(new Predicate[0]));
        };
    }

    private static String escaparLike(String termo) {
        return termo.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
