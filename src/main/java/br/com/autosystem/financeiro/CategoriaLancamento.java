package br.com.autosystem.financeiro;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Set;

// Categoria do lancamento. Minusculo no banco/JSON. Carrega o rotulo em pt-BR (igual ao
// ROTULO_CATEGORIA do front) usado na busca textual, e a regra de compatibilidade com o tipo.
public enum CategoriaLancamento {
    VENDA("venda", "Venda de veículo"),
    COMPRA_VEICULO("compra_veiculo", "Compra de veículo"),
    COMISSAO("comissao", "Comissão"),
    DESPESA_FIXA("despesa_fixa", "Despesa fixa"),
    OFICINA("oficina", "Oficina e peças"),
    MARKETING("marketing", "Marketing"),
    IMPOSTOS("impostos", "Impostos e taxas"),
    FINANCIAMENTO("financiamento", "Parcela de financiamento"),
    OUTROS("outros", "Outros"),
    // Desconto da 1a parcela de financiamento ou consorcio, custeado pela loja (V18).
    SUBSIDIO("subsidio", "Subsídio da 1ª parcela");

    // Compatibilidade categoria x tipo (store lancamento-dialog): oficina e outros valem para os dois.
    private static final Set<CategoriaLancamento> DE_ENTRADA = Set.of(VENDA, OFICINA, FINANCIAMENTO, OUTROS);
    private static final Set<CategoriaLancamento> DE_SAIDA =
            Set.of(COMPRA_VEICULO, COMISSAO, DESPESA_FIXA, OFICINA, MARKETING, IMPOSTOS, OUTROS, SUBSIDIO);

    private final String valor;
    private final String rotulo;

    CategoriaLancamento(String valor, String rotulo) {
        this.valor = valor;
        this.rotulo = rotulo;
    }

    @JsonValue
    public String getValor() {
        return valor;
    }

    public String getRotulo() {
        return rotulo;
    }

    public boolean compativelCom(TipoLancamento tipo) {
        return tipo == TipoLancamento.ENTRADA ? DE_ENTRADA.contains(this) : DE_SAIDA.contains(this);
    }

    @JsonCreator
    public static CategoriaLancamento fromValor(String valor) {
        if (valor == null) {
            return null;
        }
        for (CategoriaLancamento c : values()) {
            if (c.valor.equalsIgnoreCase(valor) || c.name().equalsIgnoreCase(valor)) {
                return c;
            }
        }
        throw new IllegalArgumentException("Categoria de lancamento invalida: " + valor);
    }
}
