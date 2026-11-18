export function dataCalendario(data: Date) {
  return `${data.getFullYear()}-${String(data.getMonth() + 1).padStart(2, "0")}-${String(data.getDate()).padStart(2, "0")}`
}

export function decimalNormalizado(valor: number, casas = 2) {
  return Number(valor.toFixed(casas))
}

export function errosDaVenda(campos: Record<string, string>, novoCliente: boolean, cpfDuplicado = false) {
  const mapa: Record<string, string> = {
    veiculo_id: "veiculo", cliente_id: "cliente", vendedor: "vendedor",
    valor_venda: "valor", data_venda: "data", forma_pagamento: "pagamento",
    financiamento_id: "pagamento", consorcio_id: "pagamento", financiamento: "pagamento",
    "financiamento.banco_id": "banco", "financiamento.valor_veiculo": "valor",
    "financiamento.entrada": "entrada", "financiamento.parcelas": "parcelas",
    "financiamento.taxa_mensal": "taxa", "financiamento.inicio": "inicio",
  }
  const erros: Record<string, string> = {}
  for (const [campo, mensagem] of Object.entries(campos)) {
    if (cpfDuplicado && (campo === "cpf" || campo === "cliente.cpf")) continue
    const destino = mapa[campo] ?? (campo.startsWith("cliente.") ? campo : novoCliente && campo === "cpf" ? "cliente.cpf" : campo)
    erros[destino] = mensagem
  }
  return erros
}
