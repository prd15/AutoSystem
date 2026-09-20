package br.com.autosystem.veiculo.dto;

import br.com.autosystem.commons.Fuso;
import br.com.autosystem.veiculo.Cambio;
import br.com.autosystem.veiculo.Combustivel;
import br.com.autosystem.veiculo.StatusVeiculo;
import br.com.autosystem.veiculo.Veiculo;

import java.math.BigDecimal;
import java.time.LocalDate;

// Saida em snake_case (config global). status/combustivel/cambio saem minusculos (via @JsonValue).
// Datas (criado_em, atualizado_em) em yyyy-mm-dd.
public record VeiculoResponse(
        Long id,
        String marca,
        String modelo,
        Integer ano,
        String cor,
        Integer quilometragem,
        BigDecimal preco,
        String placa,
        StatusVeiculo status,
        String versao,
        Combustivel combustivel,
        Cambio cambio,
        LocalDate criadoEm,
        LocalDate atualizadoEm,
        long diasEmEstoque
) {
    public static VeiculoResponse from(Veiculo v, long diasEmEstoque) {
        return new VeiculoResponse(
                v.getId(), v.getMarca(), v.getModelo(), v.getAno(), v.getCor(),
                v.getQuilometragem(), v.getPreco(), v.getPlaca(), v.getStatus(),
                v.getVersao(), v.getCombustivel(), v.getCambio(),
                Fuso.dataDe(v.getCriadoEm()), Fuso.dataDe(v.getAtualizadoEm()), diasEmEstoque
        );
    }
}
