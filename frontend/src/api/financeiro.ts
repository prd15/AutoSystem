import { api } from "./client"

import type {
  ComissaoVendedorDTO,
  DataISO,
  Decimal,
  FiltroLancamentos,
  FinanciamentoDTO,
  FinanciamentoVendaDTO,
  FinanciamentoEntrada,
  FluxoMensalDTO,
  FormaPagamento,
  LancamentoDTO,
  LancamentoEntrada,
  ResumoFinanceiroDTO,
  SaidaPorCategoriaDTO,
  SimulacaoDTO,
  SimulacaoEntrada,
  StatusFinanciamento,
} from "./tipos"

type Periodo = {
  de?: DataISO | null
  ate?: DataISO | null
}

/**
 * Cliente financeiro. Financiamentos integrado; os demais módulos mantêm seus fluxos atuais.
 */
export const financeiroApi = {
  lancamentos: {
    /** GET /api/lancamentos — `status=atrasado` é derivado no servidor. */
    listar: (
      filtro: FiltroLancamentos = {},
      signal?: AbortSignal
    ) =>
      api.get<LancamentoDTO[]>("/lancamentos", filtro, signal),

    /** POST /api/lancamentos — lançamento manual. */
    criar: (dados: LancamentoEntrada) =>
      api.post<LancamentoDTO>("/lancamentos", dados),

    /** PUT /api/lancamentos/{id} — DTO completo; com venda_id, o servidor só aplica status, forma e data. */
    atualizar: (
      id: number,
      dados: LancamentoEntrada
    ) =>
      api.put<LancamentoDTO>(`/lancamentos/${id}`, dados),

    /** PATCH /api/lancamentos/{id}/quitar — se vencido, a data vira hoje. */
    quitar: (
      id: number,
      forma: FormaPagamento
    ) =>
      api.patch<LancamentoDTO>(`/lancamentos/${id}/quitar`, {
        forma,
      }),

    /** DELETE /api/lancamentos/{id} — 409 quando gerado por venda. */
    excluir: (id: number) =>
      api.delete(`/lancamentos/${id}`),
  },

  /** GET /api/financeiro/resumo?de=&ate=. */
  resumo: (
    periodo: Periodo = {},
    signal?: AbortSignal
  ) =>
    api.get<ResumoFinanceiroDTO>(
      "/financeiro/resumo",
      periodo,
      signal
    ),

  /** GET /api/financeiro/fluxo-mensal?meses=6. */
  fluxoMensal: (
    meses = 6,
    signal?: AbortSignal
  ) =>
    api.get<FluxoMensalDTO[]>(
      "/financeiro/fluxo-mensal",
      { meses },
      signal
    ),

  /** GET /api/financeiro/saidas-por-categoria?de=&ate= — só saídas pagas. */
  saidasPorCategoria: (
    periodo: Periodo = {},
    signal?: AbortSignal
  ) =>
    api.get<SaidaPorCategoriaDTO[]>(
      "/financeiro/saidas-por-categoria",
      periodo,
      signal
    ),

  comissoes: {
    /** GET /api/comissoes?de=&ate= — agrupado por vendedor. */
    listar: (
      periodo: Periodo = {},
      signal?: AbortSignal
    ) =>
      api.get<ComissaoVendedorDTO[]>(
        "/comissoes",
        periodo,
        signal
      ),

    /** POST /api/comissoes/pagar — quita todas as pendentes do vendedor em uma transação. */
    pagar: (
      vendedor: string,
      forma: FormaPagamento
    ) =>
      api.post<{ total_pago: Decimal }>(
        "/comissoes/pagar",
        { vendedor, forma }
      ),
  },

  financiamentos: {
    /** GET /api/financiamentos — início decrescente, com veículo e cliente. */
    listar: (signal?: AbortSignal) =>
      api.get<FinanciamentoVendaDTO[]>(
        "/financiamentos",
        undefined,
        signal
      ),

    /** POST /api/financiamentos — o servidor calcula a parcela (Tabela Price). */
    criar: (dados: FinanciamentoEntrada) =>
      api.post<FinanciamentoDTO>(
        "/financiamentos",
        dados
      ),

    /** POST /api/financiamentos/{id}/primeira-parcela — admin/gerente · 422 data_pagamento · 409 fora de aguardando. */
    confirmarPrimeiraParcela: (id: number, dataPagamento: string) =>
      api.post<FinanciamentoDTO>(`/financiamentos/${id}/primeira-parcela`, { data_pagamento: dataPagamento }),

    /** PATCH /api/financiamentos/{id}/status — admin/gerente; a 1ª parcela paga vem da confirmação. */
    atualizarStatus: (id: number, status: Exclude<StatusFinanciamento, "primeira_parcela_paga">) =>
      api.patch<FinanciamentoDTO>(`/financiamentos/${id}/status`, { status }),

    /** POST /api/financiamentos/simular — cálculo no servidor, sem gravar. */
    simular: (dados: SimulacaoEntrada) =>
      api.post<SimulacaoDTO>(
        "/financiamentos/simular",
        dados
      ),
  },
}
