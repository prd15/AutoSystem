package br.com.autosystem.reserva.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

// Entrada do POST /api/reservas (snake_case no JSON). Vendedor como na venda: o vendedor logado reserva
// sempre em nome proprio; admin/gerente informam vendedor_id (ou o nome). valida_ate e opcional:
// ausente, a reserva vale pelo prazo das Configuracoes (comercial.prazo_reserva_dias).
public record ReservaRequest(

        @NotNull(message = "O veículo é obrigatório")
        Long veiculoId,

        @NotNull(message = "O cliente é obrigatório")
        Long clienteId,

        @Size(max = 100, message = "O vendedor deve ter no máximo 100 caracteres")
        String vendedor,

        Long vendedorId,

        @NotNull(message = "Informe o valor do sinal.")
        @DecimalMin(value = "0.01", message = "O sinal deve ser maior que zero.")
        @Digits(integer = 10, fraction = 2, message = "O sinal excede o formato permitido (máx. 10 dígitos e 2 casas)")
        BigDecimal valorSinal,

        LocalDate validaAte
) {
}
