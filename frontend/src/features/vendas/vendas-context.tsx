import { createContext, useCallback, useContext, useEffect, useRef, useState, type ReactNode } from "react"
import { indicadoresApi, type IndicadoresDTO, type VendaRegistradaDTO } from "@/api"
import { geracaoDaSessao, pertenceASessaoAtual } from "@/api/sessao"
import { EVENTO_VEICULOS_ATUALIZADOS } from "@/api/veiculos"

type Contexto = {
  indicadores: IndicadoresDTO | null
  erroIndicadores: string | null
  revisao: number
  aplicarVenda: (resposta: VendaRegistradaDTO) => void
  invalidarLeituras: () => void
  recarregarIndicadores: () => void
  sessaoAtiva: () => boolean
}

const VendasContext = createContext<Contexto | null>(null)

/** Montado com uma key de sessão. Nunca escreve no store do protótipo. */
export function VendasProvider({ children }: { children: ReactNode }) {
  const [indicadores, setIndicadores] = useState<IndicadoresDTO | null>(null)
  const [erroIndicadores, setErroIndicadores] = useState<string | null>(null)
  const [revisao, setRevisao] = useState(0)
  const [tentativa, setTentativa] = useState(0)
  const ciclo = useRef({ ativa: true, geracao: 0, leitura: null as AbortController | null })
  const sessao = useRef(geracaoDaSessao())

  useEffect(() => {
    const vida = ciclo.current
    vida.ativa = true
    return () => {
      vida.ativa = false
      vida.geracao++
      vida.leitura?.abort()
    }
  }, [])

  useEffect(() => {
    const controller = new AbortController()
    const vida = ciclo.current
    vida.leitura = controller
    const versao = ++vida.geracao
    indicadoresApi.resumo(controller.signal).then((dados) => {
      if (vida.ativa && pertenceASessaoAtual(sessao.current) && !controller.signal.aborted && versao === vida.geracao) {
        setIndicadores(dados)
      }
    }).catch((erro: unknown) => {
      if (!controller.signal.aborted && vida.ativa && pertenceASessaoAtual(sessao.current) && versao === vida.geracao) {
        setErroIndicadores(erro instanceof Error ? erro.message : "Não foi possível carregar os indicadores.")
      }
    })
    return () => controller.abort()
  }, [tentativa])

  const aplicarVenda = useCallback((resposta: VendaRegistradaDTO) => {
    const vida = ciclo.current
    if (!vida.ativa || !pertenceASessaoAtual(sessao.current)) return
    // Invalida a leitura anterior ANTES de aplicar o envelope. Não há outro GET de KPIs.
    vida.geracao++
    vida.leitura?.abort()
    setIndicadores(resposta.indicadores)
    setErroIndicadores(null)
    setRevisao((valor) => valor + 1)
  }, [])
  const invalidarLeituras = useCallback(() => {
    if (ciclo.current.ativa && pertenceASessaoAtual(sessao.current)) setRevisao((valor) => valor + 1)
  }, [])
  const recarregarIndicadores = useCallback(() => {
    setIndicadores(null)
    setErroIndicadores(null)
    setTentativa((valor) => valor + 1)
  }, [])
  useEffect(() => {
    if (typeof window === "undefined") return
    const atualizarEstoque = () => {
      if (ciclo.current.ativa && pertenceASessaoAtual(sessao.current)) recarregarIndicadores()
    }
    window.addEventListener(EVENTO_VEICULOS_ATUALIZADOS, atualizarEstoque)
    return () => window.removeEventListener(EVENTO_VEICULOS_ATUALIZADOS, atualizarEstoque)
  }, [recarregarIndicadores])
  const sessaoAtiva = useCallback(() => ciclo.current.ativa && pertenceASessaoAtual(sessao.current), [])

  return <VendasContext.Provider value={{ indicadores, erroIndicadores, revisao, aplicarVenda, invalidarLeituras, recarregarIndicadores, sessaoAtiva }}>{children}</VendasContext.Provider>
}

// O contexto precisa compartilhar o hook com seus consumidores; segue os providers existentes.
// eslint-disable-next-line react/only-export-components
export function useVendas() {
  const contexto = useContext(VendasContext)
  if (!contexto) throw new Error("useVendas precisa estar dentro de VendasProvider")
  return contexto
}
