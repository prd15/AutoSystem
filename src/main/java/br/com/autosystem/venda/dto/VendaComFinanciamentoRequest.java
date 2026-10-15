package br.com.autosystem.venda.dto;

import br.com.autosystem.cliente.dto.ClienteRequest;
import br.com.autosystem.financiamento.dto.FinanciamentoDaVendaRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

// Corpo de POST /api/vendas/com-financiamento (store.registrarVendaComNovoFinanciamento): a venda
// e o contrato novo, criados juntos. A forma de pagamento é sempre financiamento.
@ClienteDaVenda
public record VendaComFinanciamentoRequest(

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

        @NotNull(message = "Informe os dados do financiamento.")
        @Valid
        FinanciamentoDaVendaRequest financiamento,

        // Identifica o vendedor (admin/gerente), inclusive entre homonimos; tem prioridade sobre o nome.
        Long vendedorId
) implements ClienteDaVenda.Corpo {
}
