import type { ConsorcioDTO, ConsorcioEntrada, GrupoConsorcioDTO, StatusConsorcio, StatusConsorcioEditavel } from "@/api"

export const ROTULO_STATUS: Record<StatusConsorcio, string> = {
  em_analise: "Em análise", aguardando_primeira_parcela: "Aguardando 1ª parcela", ativo: "1ª parcela paga",
  contemplado: "Contemplado", cancelado: "Cancelado", encerrado: "Encerrado",
}
export const VARIANTE_STATUS_CONSORCIO: Record<StatusConsorcio, "outline" | "default" | "warning" | "success" | "destructive"> = {
  em_analise: "outline", aguardando_primeira_parcela: "warning", ativo: "success",
  contemplado: "default", cancelado: "destructive", encerrado: "outline",
}
export const ROTULO_TIPO_LANCE = { sem_lance: "Sem lance", livre: "Lance livre", fixo: "Lance fixo", embutido: "Lance embutido" }
export const STATUS_INICIAIS = ["em_analise", "aguardando_primeira_parcela"] as const
export const PARCELAS = [36, 48, 60, 72, 80, 100, 120]

export const ORIENTACAO_VENDEDOR = "Antes de mudar o status ou cancelar esta cota, edite-a e selecione um vendedor real."
export const ORIENTACAO_EDICAO_OBSOLETA = "Os dados desta cota foram atualizados. Feche e reabra a edição com os dados atuais antes de salvar."

/** Com a 1ª parcela confirmada a cota é da administradora: só passa a contemplada e não se exclui (docs/contrato-de-api.md). */
export const primeiraParcelaConfirmada = (status: StatusConsorcio) => status === "ativo" || status === "contemplado" || status === "encerrado"
export const podeExcluirCota = (cota: Pick<ConsorcioDTO, "status">) => !primeiraParcelaConfirmada(cota.status)

/** Situações que o PUT aceita a partir da atual, incluindo mantê-la. */
export function statusPermitidos(status: StatusConsorcio): StatusConsorcioEditavel[] {
  if (status === "ativo") return ["ativo", "contemplado"]
  if (status === "contemplado") return ["contemplado"]
  if (status === "encerrado") return []
  return ["em_analise", "aguardando_primeira_parcela", "cancelado"]
}

const centavos = (valor: number) => Math.round(valor * 100) / 100

/** Prévia do plano com as taxas do grupo; os valores definitivos vêm do servidor ao salvar. */
export function calcularPlanoConsorcio(carta: number, grupo: Pick<GrupoConsorcioDTO, "taxa_administracao" | "fundo_reserva" | "seguro">, parcelas: number) {
  const total = carta * (1 + (grupo.taxa_administracao + grupo.fundo_reserva + grupo.seguro) / 100)
  return { total: centavos(total), parcela: parcelas > 0 ? centavos(total / parcelas) : 0 }
}

/** 1ª parcela com o percentual informado, arredondando o desconto em centavos como o servidor. */
export function primeiraParcelaEstimada(parcela: number, desconto: number) {
  const emCentavos = Math.round(parcela * 100)
  return (emCentavos - Math.round((emCentavos * desconto) / 100)) / 100
}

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
    grupo: cota.grupo,
    valor_carta: cota.valor_carta, parcelas: cota.parcelas,
    data_adesao: cota.data_adesao, status,
    tipo_lance: cota.tipo_lance, valor_lance: cota.valor_lance,
    ...(cota.tipo_lance === "fixo" ? { percentual_lance: cota.percentual_lance } : {}),
  }
}
