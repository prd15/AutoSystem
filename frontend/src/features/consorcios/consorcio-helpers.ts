import type { ConsorcioDTO, ConsorcioEntrada, StatusConsorcioEditavel } from "@/api"

export const ROTULO_STATUS = {
  em_analise: "Em análise", ativo: "Ativo", contemplado: "Contemplado",
  cancelado: "Cancelado", encerrado: "Encerrado",
}
export const ROTULO_TIPO_LANCE = { sem_lance: "Sem lance", livre: "Lance livre", fixo: "Lance fixo", embutido: "Lance embutido" }
export const STATUS_INICIAIS = ["em_analise", "ativo", "contemplado"] as const
export const STATUS_EDITAVEIS = [...STATUS_INICIAIS, "cancelado"] as const
export const PARCELAS = [36, 48, 60, 72, 80, 100, 120]

export const ORIENTACAO_VENDEDOR = "Antes de mudar o status ou cancelar esta cota, edite-a e selecione um vendedor real."
export const ORIENTACAO_EDICAO_OBSOLETA = "Os dados desta cota foram atualizados. Feche e reabra a edição com os dados atuais antes de salvar."

export function precisaVincularVendedor(cota: ConsorcioDTO, perfil?: string) {
  return (perfil === "admin" || perfil === "gerente") && !cota.vendedor?.trim()
}

// Compara valores, não a identidade dos objetos devolvidos por cada GET.
export function cotaFoiAtualizada(anterior: ConsorcioDTO, atual?: ConsorcioDTO) {
  if (!atual) return true
  const { cliente: clienteAnterior, ...dadosAnteriores } = anterior
  const { cliente: clienteAtual, ...dadosAtuais } = atual
  return clienteAnterior.id !== clienteAtual.id || clienteAnterior.nome !== clienteAtual.nome ||
    (Object.keys(dadosAnteriores) as (keyof typeof dadosAnteriores)[]).some(campo => dadosAnteriores[campo] !== dadosAtuais[campo])
}

// Converte os dígitos da máscara em centavos antes de produzir o número JSON.
export function dinheiroDaMascara(valor: string) {
  const centavos = Number(valor.replace(/\D/g, ""))
  if (!Number.isSafeInteger(centavos) || centavos > 999999999999) return NaN
  return centavos / 100
}

// Lista explícita: nunca envia identidade, veículo ou valores calculados.
export function entradaDaCota(cota: ConsorcioDTO, status: StatusConsorcioEditavel): ConsorcioEntrada {
  if (cota.tipo_lance === "fixo" && cota.percentual_lance != null && !Number.isFinite(cota.percentual_lance)) throw new Error("Percentual inválido. Atualize a lista antes de alterar esta cota.")
  return {
    cliente_id: cota.cliente_id, vendedor: cota.vendedor,
    administradora: cota.administradora, grupo: cota.grupo,
    valor_carta: cota.valor_carta, parcelas: cota.parcelas,
    data_adesao: cota.data_adesao, status,
    tipo_lance: cota.tipo_lance, valor_lance: cota.valor_lance,
    ...(cota.tipo_lance === "fixo" ? { percentual_lance: cota.percentual_lance } : {}),
  }
}
