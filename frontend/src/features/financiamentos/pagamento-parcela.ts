import { useSyncExternalStore } from "react"
import { ApiError } from "@/api/client"
import { financeiroApi } from "@/api/financeiro"
import { geracaoDaSessao, pertenceASessaoAtual } from "@/api/sessao"
import type { FinanciamentoDTO } from "@/api/tipos"
import { atualizarFinanciamentos, mensagemErro } from "./use-financiamentos"

type EstadoPagamento = {
  fase: "pendente" | "reconciliando" | "incerto" | "confirmado"
  parcelasAntes: number
  minimoConfirmado: number
  resultadoIncerto: boolean
  erro?: string
}

/** PATCH /api/financiamentos/{id}/parcela só aceita contrato ativo com parcela pendente; nos demais status a API devolve 409 (docs/04). */
export function podeRegistrarParcela(contrato: Pick<FinanciamentoDTO, "status" | "parcelas" | "parcelas_pagas">): boolean {
  return contrato.status === "ativo" && contrato.parcelas_pagas < contrato.parcelas
}

/** Contrato ainda sem ativação: a parcela só pode ser registrada depois de ativá-lo. */
export function aguardaAtivacao(contrato: Pick<FinanciamentoDTO, "status">): boolean {
  return contrato.status === "em_analise" || contrato.status === "aprovado"
}

// Exclusivo de pagamentos de Financiamentos. Vive no módulo, não na aba.
// Contadores confirmados também impedem um clique sobre uma listagem antiga.
let pagamentos = new Map<number, EstadoPagamento>()
const ouvintes = new Set<() => void>()
function publicar(id: number, estado: EstadoPagamento) {
  pagamentos = new Map(pagamentos).set(id, estado)
  for (const ouvinte of ouvintes) ouvinte()
}
function assinar(ouvinte: () => void) {
  ouvintes.add(ouvinte)
  return () => { ouvintes.delete(ouvinte) }
}
const snapshot = () => pagamentos
export function usePagamentosParcela() {
  return useSyncExternalStore(assinar, snapshot, snapshot)
}

/** Consulta o resultado sem repetir o PATCH. Falhas mantêm a trava. */
export async function reconciliarPagamento(id: number): Promise<FinanciamentoDTO | null> {
  const origem = geracaoDaSessao()
  const anterior = pagamentos.get(id)
  if (!anterior || anterior.fase === "pendente" || anterior.fase === "reconciliando") return null
  publicar(id, { ...anterior, fase: "reconciliando" })
  try {
    const contratos = await financeiroApi.financiamentos.listar()
    if (!pertenceASessaoAtual(origem)) {
      publicar(id, { ...anterior, fase: "incerto" })
      return null
    }
    const contrato = contratos.find((f) => f.id === id)
    if (!contrato) throw new Error("Financiamento não encontrado na consulta. O pagamento permanece bloqueado.")
    const contagemConfirmada = contrato.parcelas_pagas >= anterior.minimoConfirmado
    const avancou = contrato.parcelas_pagas > anterior.parcelasAntes
    if (!contagemConfirmada || (anterior.resultadoIncerto && !avancou)) {
      publicar(id, { ...anterior, fase: "incerto", erro: "O resultado do pagamento ainda não foi confirmado. Verifique novamente antes de registrar outra parcela." })
      atualizarFinanciamentos()
      return null
    }
    publicar(id, { ...anterior, fase: "confirmado", minimoConfirmado: contrato.parcelas_pagas, resultadoIncerto: false, erro: undefined })
    atualizarFinanciamentos()
    return contrato
  } catch (e) {
    publicar(id, { ...anterior, fase: "incerto", erro: mensagemErro(e) })
    if (!pertenceASessaoAtual(origem)) return null
    throw e
  }
}

export async function pagarParcela(contrato: FinanciamentoDTO): Promise<FinanciamentoDTO | null> {
  const origem = geracaoDaSessao()
  const anterior = pagamentos.get(contrato.id)
  if (anterior && (anterior.fase !== "confirmado" || contrato.parcelas_pagas < anterior.minimoConfirmado)) {
    atualizarFinanciamentos()
    return null
  }
  if (!podeRegistrarParcela(contrato)) return null
  const estado: EstadoPagamento = {
    fase: "pendente", parcelasAntes: contrato.parcelas_pagas,
    minimoConfirmado: contrato.parcelas_pagas, resultadoIncerto: true,
  }
  // Reserva síncrona antes do primeiro await; uma segunda chamada não envia PATCH.
  publicar(contrato.id, estado)
  let pago: FinanciamentoDTO
  try {
    pago = await financeiroApi.financiamentos.registrarParcela(contrato.id)
  } catch (e) {
    const rejeitado = e instanceof ApiError && e.status >= 400 && e.status < 500 && e.status !== 408
    publicar(contrato.id, { ...estado, fase: "incerto", resultadoIncerto: !rejeitado, erro: mensagemErro(e) })
    if (!pertenceASessaoAtual(origem)) return null
    try { await reconciliarPagamento(contrato.id) } catch { /* Reconciliação falhou: a trava permanece. */ }
    throw e
  }
  publicar(contrato.id, { ...estado, fase: "incerto", minimoConfirmado: pago.parcelas_pagas, resultadoIncerto: false })
  // A trava pertence ao contrato: mantê-la até confirmação, mas não publicar sucesso
  // nem iniciar leituras/eventos em nome de uma sessão que já terminou.
  if (!pertenceASessaoAtual(origem)) return null
  atualizarFinanciamentos()
  try { await reconciliarPagamento(contrato.id) } catch { /* PATCH confirmado, mas leitura falhou: verificar antes de pagar outra. */ }
  return pertenceASessaoAtual(origem) ? pago : null
}
