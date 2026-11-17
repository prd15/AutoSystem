package br.com.autosystem.consorcio.dto;

import br.com.autosystem.consorcio.GrupoConsorcio;

import java.math.BigDecimal;

// Grupo para o seletor da tela. Taxas e regras de lance em percentual (16.00 = 16%): com
// lance_fixo_percentual e lance_embutido_maximo a tela mostra o valor do lance fixo e o teto do
// embutido antes de salvar.
public record GrupoConsorcioResponse(
        String codigo,
        String descricao,
        BigDecimal limiteCarta,
        BigDecimal taxaAdministracao,
        BigDecimal fundoReserva,
        BigDecimal seguro,
        BigDecimal lanceFixoPercentual,
        BigDecimal lanceEmbutidoMaximo,
        // Administradora parceira dona do grupo; nulas enquanto o admin nao vincular uma.
        Long administradoraId,
        String administradora,
        Boolean administradoraAtiva
) {
    // Os dois percentuais de lance chegam ja efetivos: o do grupo ajustado as Configuracoes, que e o
    // que o servidor aplica ao salvar.
    public static GrupoConsorcioResponse from(GrupoConsorcio g, BigDecimal lanceFixoPercentual,
                                              BigDecimal lanceEmbutidoMaximo) {
        return new GrupoConsorcioResponse(g.getCodigo(), g.getDescricao(), g.getLimiteCarta(),
                g.getTaxaAdministracao(), g.getFundoReserva(), g.getSeguro(),
                lanceFixoPercentual, lanceEmbutidoMaximo,
                g.getAdministradora() == null ? null : g.getAdministradora().getId(),
                g.getAdministradora() == null ? null : g.getAdministradora().getNome(),
                g.getAdministradora() == null ? null : g.getAdministradora().isAtivo());
    }
}
