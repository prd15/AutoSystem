package br.com.autosystem.cliente.dto;

import br.com.autosystem.commons.Formatos;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.br.CPF;

// @CPF valida o digito verificador (aceita com ou sem mascara); o servico guarda so os digitos.
public record ClienteRequest(

        @NotBlank(message = "O nome é obrigatório")
        @Size(max = 100, message = "O nome deve ter no máximo 100 caracteres")
        @Pattern(regexp = Formatos.NOME_DE_PESSOA, message = "O nome não pode conter números nem símbolos")
        String nome,

        @NotBlank(message = "O CPF é obrigatório")
        @CPF(message = "CPF inválido")
        String cpf,

        // 10 ou 11 dígitos (fixo com DDD ou celular), ignorando a máscara (parênteses, espaço, traço).
        @NotBlank(message = "O telefone é obrigatório")
        @Size(max = 20, message = "O telefone deve ter no máximo 20 caracteres")
        @Pattern(regexp = "^\\D*(\\d\\D*){10,11}$", message = "O telefone deve ter DDD e 10 ou 11 dígitos")
        String telefone,

        @Email(message = "E-mail em formato inválido")
        @Size(max = 100, message = "O e-mail deve ter no máximo 100 caracteres")
        String email
) {
}
