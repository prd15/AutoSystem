import type { Status, StatusFinanciamento } from "@/api/tipos"

export const ROTULO_STATUS: Record<Status, string> = { disponivel: "Disponível", reservado: "Reservado", vendido: "Vendido" }
export const ORDEM_STATUS: Status[] = ["disponivel", "reservado", "vendido"]
export const BANCOS = ["Banco do Brasil", "Bradesco", "Itaú", "Santander", "Caixa", "BV Financeira"]
export const PARCELAS_FINANCIAMENTO = [12, 24, 36, 48, 60, 72] as const
export const ROTULO_STATUS_FINANCIAMENTO: Record<StatusFinanciamento, string> = {
  em_analise: "Em análise", aprovado: "Aprovado", ativo: "Ativo", quitado: "Quitado", cancelado: "Cancelado",
}
