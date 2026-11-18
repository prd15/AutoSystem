import type { Status, StatusFinanciamento } from "@/api/tipos"

export const ROTULO_STATUS: Record<Status, string> = { disponivel: "Disponível", reservado: "Reservado", vendido: "Vendido" }
export const ORDEM_STATUS: Status[] = ["disponivel", "reservado", "vendido"]
export const PARCELAS_FINANCIAMENTO = [12, 24, 36, 48, 60, 72] as const
export const ROTULO_STATUS_FINANCIAMENTO: Record<StatusFinanciamento, string> = {
  em_analise: "Em análise", aprovado: "Aprovado", aguardando_primeira_parcela: "Aguardando 1ª parcela",
  primeira_parcela_paga: "1ª parcela paga", cancelado: "Cancelado",
}
export const ORDEM_STATUS_FINANCIAMENTO: StatusFinanciamento[] = ["em_analise", "aprovado", "aguardando_primeira_parcela", "primeira_parcela_paga", "cancelado"]
