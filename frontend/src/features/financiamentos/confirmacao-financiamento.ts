import { financeiroApi } from "@/api/financeiro"
import type { FinanciamentoDTO } from "@/api/tipos"
import type { AlvoPrimeiraParcela } from "@/components/acao-primeira-parcela"
import { criarConfirmacaoPrimeiraParcela } from "@/lib/confirmacao-primeira-parcela"
import { atualizarFinanciamentos } from "./use-financiamentos"

export const confirmacaoFinanciamento = criarConfirmacaoPrimeiraParcela<FinanciamentoDTO>({
  enviar: (id, dataPagamento) => financeiroApi.financiamentos.confirmarPrimeiraParcela(id, dataPagamento),
  listar: () => financeiroApi.financiamentos.listar(),
  atualizar: atualizarFinanciamentos,
})

export const alvoFinanciamento = (f: FinanciamentoDTO): AlvoPrimeiraParcela => ({
  titulo: `Contrato #${String(f.id).padStart(4, "0")} · ${f.banco} · ${f.cliente?.nome ?? "cliente"}`,
  vencimento: f.inicio,
  parcela: f.valor_parcela,
  comDesconto: f.primeira_parcela_com_desconto,
  desconto: f.desconto_primeira_parcela,
})

/** Em análise ou aprovado: falta liberar o contrato antes de confirmar a 1ª parcela. */
export const avisoLiberacaoFinanciamento = (f: Pick<FinanciamentoDTO, "status">) =>
  f.status === "em_analise" || f.status === "aprovado" ? "Libere o contrato para confirmar a 1ª parcela." : undefined
