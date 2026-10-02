package br.com.autosystem.venda.dto;

import br.com.autosystem.cliente.dto.ClienteRequest;
import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// Regra do cliente da venda (decisao do P.O. de 18/09/2026): cliente_id (existente) OU cliente
// (cadastro rapido), exatamente um. Validada junto com os demais campos, para o 422 trazer
// "campos.cliente_id" ao lado dos outros erros do formulario.
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ClienteDaVenda.Validador.class)
public @interface ClienteDaVenda {

    String SEM_CLIENTE = "O cliente é obrigatório";
    String CLIENTE_DUPLICADO = "Informe o cliente cadastrado ou os dados de um cliente novo, não os dois.";

    String message() default SEM_CLIENTE;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    // O que os dois corpos de venda tem em comum quanto ao cliente.
    interface Corpo {
        Long clienteId();

        ClienteRequest cliente();
    }

    class Validador implements ConstraintValidator<ClienteDaVenda, Corpo> {

        @Override
        public boolean isValid(Corpo corpo, ConstraintValidatorContext ctx) {
            if (corpo == null) {
                return true;
            }
            String erro = erro(corpo.clienteId(), corpo.cliente());
            if (erro == null) {
                return true;
            }
            // Erro no campo cliente_id (e nao no objeto), como o formulario espera.
            ctx.disableDefaultConstraintViolation();
            ctx.buildConstraintViolationWithTemplate(erro).addPropertyNode("clienteId").addConstraintViolation();
            return false;
        }

        // Mensagem do erro, ou null quando ha exatamente um dos dois.
        public static String erro(Long clienteId, ClienteRequest cliente) {
            if (clienteId != null && cliente != null) {
                return CLIENTE_DUPLICADO;
            }
            if (clienteId == null && cliente == null) {
                return SEM_CLIENTE;
            }
            return null;
        }
    }
}
