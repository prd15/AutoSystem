package br.com.autosystem.funcionario.dto;

import br.com.autosystem.commons.Formatos;
import br.com.autosystem.funcionario.Cargo;
import br.com.autosystem.funcionario.StatusFuncionario;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

// Dados de entrada do cadastro/edicao de funcionario. Validacao de formato no front e AQUI
// (back = fonte da verdade). Aqui o CPF so precisa ter 11 digitos (com ou sem mascara); o digito
// verificador e conferido no FuncionarioService, que sabe se o CPF e novo ou se e o que ja estava
// gravado (cadastro antigo com CPF invalido continua editavel).
public record FuncionarioRequest(

        @NotBlank(message = "O nome é obrigatório")
        @Size(max = 100, message = "O nome deve ter no máximo 100 caracteres")
        @Pattern(regexp = Formatos.NOME_DE_PESSOA, message = "O nome não pode conter números nem símbolos")
        String nome,

        @NotBlank(message = "O CPF é obrigatório")
        @Pattern(regexp = "^\\D*(\\d\\D*){11}$", message = "O CPF deve ter 11 dígitos")
        String cpf,

        @NotBlank(message = "O telefone é obrigatório")
        @Size(max = 20, message = "O telefone deve ter no máximo 20 caracteres")
        @Pattern(regexp = Formatos.TELEFONE, message = "O telefone deve ter DDD e 10 ou 11 dígitos")
        String telefone,

        @Email(message = "E-mail em formato inválido")
        @Size(max = 150, message = "O e-mail deve ter no máximo 150 caracteres")
        String email,

        @NotNull(message = "O cargo é obrigatório")
        Cargo cargo,

        // Opcional: quando ausente vira 0. Para cargo diferente de vendedor o servico grava 0.
        @DecimalMin(value = "0.00", message = "A comissão não pode ser negativa")
        @DecimalMax(value = "100.00", message = "A comissão não pode passar de 100%")
        @Digits(integer = 3, fraction = 2, message = "A comissão excede o formato permitido (máx. 3 dígitos e 2 casas)")
        BigDecimal comissao,

        // Opcional: quando ausente, o servico assume ATIVO.
        StatusFuncionario status,

        // A data minima (01/01/1950) e conferida no service.
        @NotNull(message = "A data de admissão é obrigatória")
        @PastOrPresent(message = "A data de admissão não pode ser futura")
        LocalDate dataAdmissao
) {
}
