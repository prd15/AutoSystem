import { useCallback, useEffect, useRef, useState, type ReactNode } from "react"
import { consorciosApi, type ConsorcioDTO } from "@/api"
import { useVendas } from "@/features/vendas/vendas-context"
import { geracaoDaSessao, pertenceASessaoAtual } from "@/api/sessao"
import { assinarAtualizacaoConsorcios, ConsorciosContext } from "./use-consorcios"

// Uma instância por sessão: página e badge compartilham a mesma consulta.
export function ConsorciosProvider({ children }: { children: ReactNode }) {
  const { revisao } = useVendas()
  const sessao = useRef(geracaoDaSessao())
  const [consorcios, setConsorcios] = useState<ConsorcioDTO[]>([])
  const [carregando, setCarregando] = useState(true)
  const [carregado, setCarregado] = useState(false)
  const [erro, setErro] = useState<string | null>(null)
  const controle = useRef<AbortController | null>(null)
  const versao = useRef(0)
  const ativo = useRef(false)

  const cancelarConsulta = useCallback(() => {
    ++versao.current
    controle.current?.abort()
  }, [])

  const recarregar = useCallback(async () => {
    if (!ativo.current || !pertenceASessaoAtual(sessao.current)) return false
    controle.current?.abort()
    const controller = new AbortController()
    controle.current = controller
    const atual = ++versao.current
    setCarregando(true)
    setErro(null)
    try {
      const lista = await consorciosApi.listar(controller.signal)
      if (!ativo.current || !pertenceASessaoAtual(sessao.current) || atual !== versao.current) return false
      setConsorcios(lista)
      setCarregado(true)
      return true
    } catch (e) {
      if (!ativo.current || !pertenceASessaoAtual(sessao.current) || atual !== versao.current || controller.signal.aborted) return false
      setErro(e instanceof Error ? e.message : "Não foi possível carregar os consórcios.")
      return false
    } finally {
      if (ativo.current && pertenceASessaoAtual(sessao.current) && atual === versao.current) setCarregando(false)
    }
  }, [])

  const reconciliar = useCallback(async (cota?: ConsorcioDTO, excluidoId?: number) => {
    if (!ativo.current || !pertenceASessaoAtual(sessao.current)) return false
    setConsorcios(lista => {
      const restantes = lista.filter(item => item.id !== (cota?.id ?? excluidoId))
      return cota ? [cota, ...restantes] : restantes
    })
    return recarregar()
  }, [recarregar])

  useEffect(() => {
    let vigente = true
    ativo.current = true
    // Coalesce a montagem de StrictMode antes de iniciar a consulta externa.
    queueMicrotask(() => { if (vigente) void recarregar() })
    return () => {
      vigente = false
      ativo.current = false
      cancelarConsulta()
    }
  }, [recarregar, cancelarConsulta, revisao])

  useEffect(() => assinarAtualizacaoConsorcios(() => { void recarregar() }), [recarregar])

  return <ConsorciosContext.Provider value={{ consorcios, carregando, carregado, erro, recarregar, reconciliar }}>{children}</ConsorciosContext.Provider>
}
