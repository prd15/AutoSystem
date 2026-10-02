import { api } from "./client";
import type {
  DataISO,
  VendaComFinanciamentoEntrada,
  VendaDTO,
  VendaDetalheDTO,
  VendaEntrada,
  VendaRegistradaDTO,
} from "./tipos";

/** Equivalentes no protótipo: store.listarVendas, registrarVenda, registrarVendaComNovoFinanciamento. */
export const vendasApi = {
  /** GET /api/vendas?de=&ate= — mais recente primeiro, com veículo e cliente embutidos. */
  listar: (
    periodo: { de?: DataISO | null; ate?: DataISO | null } = {},
    signal?: AbortSignal,
  ) => api.get<VendaDTO[]>("/vendas", periodo, signal),

  /** GET /api/vendas/{id} — detalhe com o financiamento e o consórcio usados. */
  obter: (id: number, signal?: AbortSignal) =>
    api.get<VendaDetalheDTO>(`/vendas/${id}`, undefined, signal),

  /**
   * POST /api/vendas — registra a venda (à vista, financiamento existente ou
   * consórcio), com cliente cadastrado ou novo, numa única transação: veículo
   * vendido, contrato/cota atualizados, entrada no caixa e comissão.
   * Responde `{ venda, indicadores }` para a tela atualizar os KPIs.
   */
  registrar: (dados: VendaEntrada) =>
    api.post<VendaRegistradaDTO>("/vendas", dados),

  /**
   * POST /api/vendas/com-financiamento — cria o financiamento (ativo) e a
   * venda financiada por ele na mesma transação.
   */
  registrarComFinanciamento: (dados: VendaComFinanciamentoEntrada) =>
    api.post<VendaRegistradaDTO>("/vendas/com-financiamento", dados),
};
