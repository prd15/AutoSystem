package br.com.autosystem.veiculo.dto;

import br.com.autosystem.commons.Formatos;
import br.com.autosystem.veiculo.Cambio;
import br.com.autosystem.veiculo.Combustivel;
import br.com.autosystem.veiculo.StatusVeiculo;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record VeiculoRequest(

        @NotBlank(message = "A marca é obrigatória")
        @Size(max = 50, message = "A marca deve ter no máximo 50 caracteres")
        @Pattern(regexp = Formatos.COM_ALGUMA_LETRA, message = "A marca deve ter pelo menos uma letra")
        String marca,

        @NotBlank(message = "O modelo é obrigatório")
        @Size(max = 50, message = "O modelo deve ter no máximo 50 caracteres")
        @Pattern(regexp = Formatos.COM_ALGUMA_LETRA, message = "O modelo deve ter pelo menos uma letra")
        String modelo,

        @NotNull(message = "O ano é obrigatório")
        Integer ano,

        @NotBlank(message = "A cor é obrigatória")
        @Size(max = 30, message = "A cor deve ter no máximo 30 caracteres")
        @Pattern(regexp = Formatos.COR, message = "A cor deve ter apenas letras e espaços")
        String cor,

        @NotNull(message = "A quilometragem é obrigatória")
        @PositiveOrZero(message = "A quilometragem deve ser igual ou maior que zero")
        @Max(value = 9_999_999, message = "A quilometragem deve ser de no máximo 9.999.999 km")
        Integer quilometragem,

        @NotNull(message = "O preço é obrigatório")
        @DecimalMin(value = "0.01", message = "O preço deve ser maior que zero")
        @Digits(integer = 10, fraction = 2, message = "O preço excede o formato permitido (máx. 10 dígitos e 2 casas)")
        BigDecimal preco,

        // Opcional; aceita minusculo/maiusculo. Padrao antigo (ABC1234) e Mercosul (ABC1D23).
        @Pattern(regexp = "^$|^[A-Za-z]{3}[0-9][A-Za-z0-9][0-9]{2}$",
                message = "Placa inválida (use ABC1D23 ou ABC1234)")
        String placa,

        // Opcional; ausente vira DISPONIVEL no servico.
        StatusVeiculo status,

        // Atributos descritivos opcionais. combustivel/cambio invalidos -> 400 (enum @JsonCreator).
        @Size(max = 50, message = "A versão deve ter até 50 caracteres.")
        String versao,

        Combustivel combustivel,

        Cambio cambio
) {
    // O intervalo do ano (1950..ano seguinte) e validado no VeiculoService, para a chave de
    // erro sair como 'ano' (e nao 'ano_valido' de um @AssertTrue).
}
