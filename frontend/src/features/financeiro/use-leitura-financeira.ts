import { useCallback, useEffect, useLayoutEffect, useRef, useState } from "react"
import { geracaoDaSessao, pertenceASessaoAtual } from "@/api/sessao"

export type LeituraFinanceira<T> = {
  dados: T | null
  carregando: boolean
  erro: string | null
  recarregar: () => Promise<boolean>
}

/** Cada resultado pertence à chave e à sessão que iniciaram a consulta. */
export function useLeituraFinanceira<T>(chave: string, carregar: (signal: AbortSignal) => Promise<T>, habilitado = true): LeituraFinanceira<T> {
  const [estado, setEstado] = useState<{ chave: string; dados: T | null; carregando: boolean; erro: string | null } | null>(null)
  const [sessao] = useState(geracaoDaSessao)
  const vida = useRef({ ativa: false, versao: 0, controller: null as AbortController | null, chave })
  const consulta = useRef({ chave, carregar, habilitado })
  useLayoutEffect(() => {
    consulta.current = { chave, carregar, habilitado }
    vida.current.chave = chave
  }, [chave, carregar, habilitado])

  const recarregar = useCallback(async () => {
    const ciclo = vida.current
    const { chave, carregar, habilitado } = consulta.current
    if (!ciclo.ativa || !pertenceASessaoAtual(sessao)) return false
    // Uma aba desabilitada não precisa de leitura; será carregada quando aberta.
    if (!habilitado) return true
    ciclo.controller?.abort()
    const controller = new AbortController()
    ciclo.controller = controller
    const versao = ++ciclo.versao
    const vigente = () => ciclo.ativa && pertenceASessaoAtual(sessao) && ciclo.chave === chave && ciclo.versao === versao && !controller.signal.aborted
    setEstado(anterior => ({ chave, dados: anterior?.chave === chave ? anterior.dados : null, carregando: true, erro: null }))
    try {
      const dados = await carregar(controller.signal)
      if (!vigente()) return false
      setEstado({ chave, dados, carregando: false, erro: null })
      return true
    } catch (e) {
      if (!vigente()) return false
      setEstado(anterior => ({ chave, dados: anterior?.chave === chave ? anterior.dados : null, carregando: false, erro: e instanceof Error ? e.message : "Não foi possível carregar os dados financeiros." }))
      return false
    }
  }, [sessao])

  useEffect(() => {
    const ciclo = vida.current
    ciclo.ativa = true
    let vigente = true
    queueMicrotask(() => { if (vigente && habilitado) void recarregar() })
    return () => {
      vigente = false
      ciclo.ativa = false
      ++ciclo.versao
      ciclo.controller?.abort()
    }
  }, [chave, carregar, recarregar, habilitado])

  const atual = habilitado && pertenceASessaoAtual(sessao) && estado?.chave === chave ? estado : null
  return { dados: atual?.dados ?? null, carregando: habilitado && (atual?.carregando ?? true), erro: atual?.erro ?? null, recarregar }
}
