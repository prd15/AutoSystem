import type { LancamentoDTO } from "@/api"

type Origem = Pick<LancamentoDTO, "categoria" | "venda_id">

/** Lançamento criado pelo sistema: venda registrada ou subsídio da 1ª parcela. */
export const lancamentoAutomatico = (lancamento: Origem) =>
  lancamento.categoria === "subsidio" || (lancamento.venda_id !== null && lancamento.venda_id !== undefined)

export const origemLancamento = (lancamento: Origem) =>
  lancamento.categoria === "subsidio" ? "Gerado pela confirmação da 1ª parcela" : "Gerado por uma venda"
