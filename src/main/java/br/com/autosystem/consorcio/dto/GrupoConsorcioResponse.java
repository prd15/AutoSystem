package br.com.autosystem.consorcio.dto;

import br.com.autosystem.consorcio.GrupoConsorcio;

import java.math.BigDecimal;

// Grupo para o seletor da tela. Taxas em percentual (16.00 = 16%).
public record GrupoConsorcioResponse(
        String codigo,
        String descricao,
        BigDecimal limiteCarta,
        BigDecimal taxaAdministracao,
        BigDecimal fundoReserva,
        BigDecimal seguro
) {
    public static GrupoConsorcioResponse from(GrupoConsorcio g) {
        return new GrupoConsorcioResponse(g.getCodigo(), g.getDescricao(), g.getLimiteCarta(),
                g.getTaxaAdministracao(), g.getFundoReserva(), g.getSeguro());
    }
}
