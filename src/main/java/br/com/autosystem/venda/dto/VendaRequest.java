package br.com.autosystem.venda.dto;

import br.com.autosystem.cliente.dto.ClienteRequest;
import br.com.autosystem.venda.FormaPagamentoVenda;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

// Corpo de POST /api/vendas (store.registrarVenda). JSON em snake_case.
// Cliente: cliente_id (existente) OU cliente (cadastro rápido, criado na mesma transação da venda);
// exatamente um dos dois, conferido no service. financiamento_id/consorcio_id conforme a forma.
@ClienteDaVenda
public record VendaRequest(

        @NotNull(message = "O veículo é obrigatório")
        Long veiculoId,

        Long clienteId,

        @Valid
        ClienteRequest cliente,

        // Nome do vendedor (admin/gerente). Obrigatório quando não vem o vendedor_id; o vendedor
        // logado registra sempre em nome próprio e não precisa mandar nenhum dos dois.
        @Size(max = 100, message = "O vendedor deve ter no máximo 100 caracteres")
        String vendedor,

        @NotNull(message = "O valor da venda é obrigatório")
        @DecimalMin(value = "0.01", message = "O valor da venda deve ser maior que zero.")
        @Digits(integer = 10, fraction = 2, message = "O valor da venda excede o formato permitido (máx. 10 dígitos e 2 casas)")
        BigDecimal valorVenda,

        @NotNull(message = "A data da venda é obrigatória")
        @PastOrPresent(message = "A data da venda não pode ser futura")
        LocalDate dataVenda,

        @NotNull(message = "A forma de pagamento é obrigatória")
        FormaPagamentoVenda formaPagamento,

        Long financiamentoId,

        Long consorcioId,

        // Identifica o vendedor (admin/gerente), inclusive entre homonimos; tem prioridade sobre o nome.
        Long vendedorId
) implements ClienteDaVenda.Corpo {
}
