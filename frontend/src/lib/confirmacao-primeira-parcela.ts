import { useSyncExternalStore } from "react"
import { ApiError } from "@/api/client"
import { geracaoDaSessao, pertenceASessaoAtual } from "@/api/sessao"

type ItemConfirmavel = { id: number; status: string }

export type EstadoConfirmacao = {
  fase: "pendente" | "verificando" | "incerto" | "confirmado"
  erro?: string
}

export type ResultadoVerificacao<T> = { situacao: "confirmada"; item: T } | { situacao: "nao_registrada" }

/** POST de confirmação só aceita quem aguarda a 1ª parcela; nos demais status a API devolve 409 (docs/contrato-de-api.md). */
export function podeConfirmarPrimeiraParcela(item: Pick<ItemConfirmavel, "status">) {
  return item.status === "aguardando_primeira_parcela"
}

const mensagemDe = (erro: unknown) => (erro instanceof Error ? erro.message : "Não foi possível concluir a operação.")

/**
 * Confirmação da 1ª parcela de um tipo de registro (contrato ou cota). O estado vive no módulo, não na
 * tela: a reserva é síncrona, sobrevive à troca de aba e impede um segundo envio. Resposta incerta (rede,
 * 5xx) mantém a trava até uma consulta dizer o que aconteceu; quem encerra a sessão não anuncia resultado.
 */
export function criarConfirmacaoPrimeiraParcela<T extends ItemConfirmavel>({ enviar, listar, atualizar }: {
  enviar: (id: number, dataPagamento: string) => Promise<T>
  listar: () => Promise<T[]>
  atualizar: () => void
}) {
  let estados = new Map<number, EstadoConfirmacao>()
  const ouvintes = new Set<() => void>()

  function publicar(id: number, estado: EstadoConfirmacao | null) {
    estados = new Map(estados)
    if (estado) estados.set(id, estado)
    else estados.delete(id)
    for (const ouvinte of ouvintes) ouvinte()
  }
  const assinar = (ouvinte: () => void) => {
    ouvintes.add(ouvinte)
    return () => { ouvintes.delete(ouvinte) }
  }
  const instantaneo = () => estados

  /** Consulta o resultado sem repetir o POST. Falha na consulta mantém a trava. */
  async function verificar(id: number): Promise<ResultadoVerificacao<T> | null> {
    const origem = geracaoDaSessao()
    const anterior = estados.get(id)
    if (!anterior || anterior.fase === "pendente" || anterior.fase === "verificando") return null
    publicar(id, { fase: "verificando" })
    try {
      const lista = await listar()
      if (!pertenceASessaoAtual(origem)) {
        publicar(id, anterior)
        return null
      }
      const item = lista.find((registro) => registro.id === id)
      if (!item) throw new Error("Registro não encontrado na consulta. A confirmação continua bloqueada.")
      atualizar()
      // Ainda aguardando: o POST não valeu. Repetir é seguro, porque a API recusa a 2ª confirmação (409).
      if (podeConfirmarPrimeiraParcela(item)) {
        publicar(id, null)
        return { situacao: "nao_registrada" }
      }
      publicar(id, { fase: "confirmado" })
      return { situacao: "confirmada", item }
    } catch (erro) {
      publicar(id, { fase: "incerto", erro: mensagemDe(erro) })
      if (!pertenceASessaoAtual(origem)) return null
      throw erro
    }
  }

  async function confirmar(item: T, dataPagamento: string): Promise<T | null> {
    const origem = geracaoDaSessao()
    if (estados.has(item.id)) {
      atualizar()
      return null
    }
    if (!podeConfirmarPrimeiraParcela(item)) return null
    // Reserva síncrona antes do primeiro await: uma segunda chamada não envia outro POST.
    publicar(item.id, { fase: "pendente" })
    let confirmado: T
    try {
      confirmado = await enviar(item.id, dataPagamento)
    } catch (erro) {
      const recusado = erro instanceof ApiError && erro.status >= 400 && erro.status < 500 && erro.status !== 408
      if (recusado) {
        // A API respondeu que não: nada foi gravado, e a data pode ser corrigida.
        publicar(item.id, null)
        if (!pertenceASessaoAtual(origem)) return null
        if (erro.status === 409) atualizar()
        throw erro
      }
      publicar(item.id, { fase: "incerto", erro: mensagemDe(erro) })
      if (!pertenceASessaoAtual(origem)) return null
      let resultado: ResultadoVerificacao<T> | null = null
      try { resultado = await verificar(item.id) } catch { /* A consulta falhou: a trava permanece. */ }
      if (resultado?.situacao === "confirmada") return resultado.item
      throw erro
    }
    // A trava pertence ao registro, mas uma sessão encerrada não anuncia nem dispara leituras.
    if (!pertenceASessaoAtual(origem)) {
      publicar(item.id, { fase: "incerto" })
      return null
    }
    publicar(item.id, { fase: "confirmado" })
    atualizar()
    return confirmado
  }

  return {
    confirmar,
    verificar,
    assinar,
    instantaneo,
  }
}

export type ConfirmacaoPrimeiraParcela<T extends ItemConfirmavel> = ReturnType<typeof criarConfirmacaoPrimeiraParcela<T>>

export function useEstadosConfirmacao<T extends ItemConfirmavel>(confirmacao: ConfirmacaoPrimeiraParcela<T>) {
  return useSyncExternalStore(confirmacao.assinar, confirmacao.instantaneo, confirmacao.instantaneo)
}
