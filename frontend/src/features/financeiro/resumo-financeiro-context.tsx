import { createContext, useCallback, useContext, useRef, useState, type ReactNode } from "react"
import { financeiroApi, type ResumoFinanceiroDTO } from "@/api"
import { useAuth } from "@/auth-context"
import { useVendas } from "@/features/vendas/vendas-context"
import { useLeituraFinanceira, type LeituraFinanceira } from "./use-leitura-financeira"

type Contexto = LeituraFinanceira<ResumoFinanceiroDTO> & {
  revisao: number
  revisaoFinanceira: number
  invalidar: () => Promise<boolean>
  pagando: boolean
  iniciarPagamento: () => boolean
  finalizarPagamento: () => void
}
const ResumoFinanceiroContext = createContext<Contexto | null>(null)
const carregarResumo = (signal: AbortSignal) => financeiroApi.resumo({}, signal)

export function ResumoFinanceiroProvider({ children }: { children: ReactNode }) {
  const { usuario } = useAuth()
  const podeConsultar = usuario?.perfil === "admin" || usuario?.perfil === "gerente"
  const { revisao: revisaoVendas, sessaoAtiva } = useVendas()
  const [revisaoLocal, setRevisaoLocal] = useState(0)
  const [pagando, setPagando] = useState(false)
  const trava = useRef(false)
  const iniciarPagamento = useCallback(() => {
    if (!podeConsultar || trava.current || !sessaoAtiva()) return false
    trava.current = true
    setPagando(true)
    return true
  }, [podeConsultar, sessaoAtiva])
  const finalizarPagamento = useCallback(() => {
    trava.current = false
    if (sessaoAtiva()) setPagando(false)
  }, [sessaoAtiva])
  const revisao = revisaoVendas + revisaoLocal
  // O fluxo observa a revisão; o resumo global é recarregado explicitamente.
  const leitura = useLeituraFinanceira(`resumo:${revisaoVendas}`, carregarResumo, podeConsultar)
  const { recarregar } = leitura
  const invalidar = useCallback(() => {
    if (!sessaoAtiva()) return Promise.resolve(false)
    setRevisaoLocal(v => v + 1)
    return recarregar()
  }, [recarregar, sessaoAtiva])
  return <ResumoFinanceiroContext.Provider value={{ ...leitura, revisao, revisaoFinanceira: revisaoLocal, invalidar, pagando, iniciarPagamento, finalizarPagamento }}>{children}</ResumoFinanceiroContext.Provider>
}

// O hook e o provider compartilham a mesma instância do contexto.
// eslint-disable-next-line react/only-export-components
export function useResumoFinanceiro() {
  const contexto = useContext(ResumoFinanceiroContext)
  if (!contexto) throw new Error("ResumoFinanceiroProvider ausente")
  return contexto
}
