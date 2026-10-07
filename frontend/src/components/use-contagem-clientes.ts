import { useCallback, useEffect, useState } from "react"
import { clientesApi, EVENTO_CLIENTES_ATUALIZADOS } from "@/api/clientes"
import { geracaoDaSessao, pertenceASessaoAtual } from "@/api/sessao"
import { useVendas } from "@/features/vendas/vendas-context"

/** O shell só consulta clientes ao montar ou quando um cadastro/venda muda os dados. */
export function useContagemClientes() {
  const { revisao } = useVendas()
  const [tentativa, setTentativa] = useState(0)
  const sessao = geracaoDaSessao()
  const identidade = `${sessao}:${revisao}:${tentativa}`
  const [resultado, setResultado] = useState<{ identidade: string; total?: number; erro?: string } | null>(null)
  const recarregar = useCallback(() => setTentativa(atual => atual + 1), [])
  useEffect(() => {
    window.addEventListener(EVENTO_CLIENTES_ATUALIZADOS, recarregar)
    return () => window.removeEventListener(EVENTO_CLIENTES_ATUALIZADOS, recarregar)
  }, [recarregar])
  useEffect(() => {
    const controller = new AbortController()
    clientesApi.listar(undefined, controller.signal).then(dados => {
      if (!controller.signal.aborted && pertenceASessaoAtual(sessao)) setResultado({ identidade, total: dados.length })
    }).catch((erro: unknown) => {
      if (!controller.signal.aborted && pertenceASessaoAtual(sessao)) setResultado({ identidade, erro: erro instanceof Error ? erro.message : "Não foi possível consultar os clientes." })
    })
    return () => controller.abort()
  }, [identidade, sessao])
  const atual = resultado?.identidade === identidade
  return { total: atual ? resultado.total : undefined, erro: atual ? resultado.erro : undefined, carregando: !atual, recarregar }
}
