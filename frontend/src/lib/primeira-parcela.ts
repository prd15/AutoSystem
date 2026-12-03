import type { StatusFinanciamento } from "@/api/tipos"

/** Quem recebe as parcelas depois da 1ª: o banco ou a administradora (docs/regras-de-negocio.md). */
export type Instituicao = "banco" | "administradora"

export const AVISO_DEMAIS_PARCELAS: Record<Instituicao, string> = {
  banco: "As demais parcelas são pagas direto ao banco.",
  administradora: "As demais parcelas são pagas direto à administradora.",
}

export const VARIANTE_STATUS_FINANCIAMENTO: Record<StatusFinanciamento, "outline" | "default" | "warning" | "success" | "destructive"> = {
  em_analise: "outline",
  aprovado: "default",
  aguardando_primeira_parcela: "warning",
  primeira_parcela_paga: "success",
  cancelado: "destructive",
}

export const percentualBR = (valor: number) =>
  `${valor.toLocaleString("pt-BR", { maximumFractionDigits: 2 })}%`

/** Valor em aberto: vencida a 1ª parcela, o desconto não vale mais para um pagamento feito agora. */
export const valorPrimeiraParcela = (item: { em_atraso: boolean; valor_parcela: number; primeira_parcela_com_desconto: number }) =>
  item.em_atraso ? item.valor_parcela : item.primeira_parcela_com_desconto

export const textoAtraso = (dias: number) =>
  `1ª parcela em atraso há ${dias} ${dias === 1 ? "dia" : "dias"}`
