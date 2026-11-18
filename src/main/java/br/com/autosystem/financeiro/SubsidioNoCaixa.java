package br.com.autosystem.financeiro;

import java.math.BigDecimal;
import java.time.LocalDate;

// O que o caixa precisa saber para lancar o subsidio da 1a parcela (desconto custeado pela loja), sem o
// financeiro depender dos pacotes de financiamento e consorcio. origem: "Financiamento #12 · Banco X ·
// Cliente". veiculoId pode ser nulo (cota de consorcio sem veiculo).
public record SubsidioNoCaixa(String origem, BigDecimal valor, LocalDate data, Long veiculoId) {
}
