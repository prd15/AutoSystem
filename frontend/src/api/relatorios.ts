import { api } from "./client"

export type RelatorioDTO = {
  vendas: number
  faturamento: number
  ticket_medio: number
  veiculos_em_estoque: number
  valor_estoque: number
  ranking: {
    vendedor_id: number
    nome: string
    quantidade: number
    total: number
    comissao: number
  }[]
  por_pagamento: {
    forma: "avista" | "financiamento" | "consorcio"
    quantidade: number
  }[]
}

type PeriodoRelatorios = { de?: string; ate?: string }

export const relatoriosApi = {
  /** Limites civis inclusivos; sem parâmetros, todo o período. Estoque sempre atual. */
  obter: (periodo: PeriodoRelatorios = {}, signal?: AbortSignal) =>
    api.get<RelatorioDTO>("/relatorios", periodo, signal),
}
